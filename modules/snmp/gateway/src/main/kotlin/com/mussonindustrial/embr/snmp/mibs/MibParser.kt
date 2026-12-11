package com.mussonindustrial.embr.snmp.mibs

class MibParser(
    text: String,
    private val source: String,
    private val keepsDescriptions: Boolean = false,
) {

    private val reader = SmiReader(SmiLexer(text))
    private val problems = mutableListOf<MibProblem>()

    fun parse(): Result {
        val modules = mutableListOf<MibModule>()
        while (moveToNextModule()) {
            modules += parseModule()
        }
        if (modules.isEmpty()) problem(0, "No MIB module definition was found.")
        return Result(modules, problems.toList())
    }

    private fun moveToNextModule(): Boolean {
        while (!reader.isAtEnd) {
            val token = reader.peek()
            val next = reader.peek(1)
            if (
                token.kind == SmiToken.Kind.WORD &&
                    (next.isWord("DEFINITIONS") || next.isSymbol("{"))
            ) {
                return true
            }
            reader.skip()
        }
        return false
    }

    private fun parseModule(): MibModule {
        val firstProblem = problems.size
        val module = ModuleBuilder(reader.word())
        try {
            if (reader.peek().isSymbol("{")) reader.skipBalanced()
            reader.expectWord("DEFINITIONS")
            reader.skipPast("::=")
            reader.expectWord("BEGIN")
            parseBody(module)
        } catch (e: SmiReader.SmiSyntaxError) {
            problem(e.line, "${module.name}: ${e.message}")
        }
        return module.build(source, problems.subList(firstProblem, problems.size).toList())
    }

    private fun parseBody(module: ModuleBuilder) {
        while (!reader.isAtEnd) {
            val token = reader.peek()
            val start = reader.position
            try {
                when {
                    token.isWord("END") -> {
                        reader.skip()
                        return
                    }
                    token.isWord("IMPORTS") -> parseImports(module)
                    token.isWord("EXPORTS") -> reader.skipPast(";")
                    reader.peek(1).isWord("MACRO") -> skipMacro()
                    token.kind == SmiToken.Kind.WORD -> parseAssignment(module)
                    else -> reader.fail("Unexpected '${token.text}'.")
                }
            } catch (e: SmiReader.SmiSyntaxError) {
                problem(e.line, "${module.name}: ${e.message}")
                recover(start)
            }
        }
        problem(reader.line, "${module.name}: The module has no END.")
    }

    private fun recover(start: Int) {
        if (reader.position <= start) reader.skip()
        while (!reader.isAtEnd && !isStatementStart()) reader.skip()
    }

    private fun parseImports(module: ModuleBuilder) {
        reader.skip()
        val symbols = mutableListOf<String>()
        while (!reader.isAtEnd && !reader.takeIfSymbol(";")) {
            val token = reader.peek()
            when {
                token.isWord("FROM") -> {
                    reader.skip()
                    val from = reader.word().let { MODULE_ALIASES[it] ?: it }
                    symbols.forEach { module.imports[it] = from }
                    symbols.clear()
                }
                symbols.isEmpty() && isStatementStart() -> {
                    problem(token.line, "${module.name}: IMPORTS has no ';'.")
                    return
                }
                token.kind == SmiToken.Kind.WORD -> symbols += reader.take().text
                else -> reader.skip()
            }
        }
    }

    private fun skipMacro() {
        reader.skip(2)
        reader.skipPast("::=")
        while (!reader.isAtEnd && !reader.take().isWord("END")) continue
    }

    private fun parseAssignment(module: ModuleBuilder) {
        val line = reader.peek().line
        val name = reader.word()
        if (reader.takeIfSymbol("::=")) return parseTypeAssignment(module, name, line)
        val macro = macroName()
        val clauses = Clauses()
        while (!reader.takeIfSymbol("::=")) {
            if (reader.isAtEnd || isStatementStartInClauses()) reader.fail("'$name' has no '::='.")
            parseClause(clauses)
        }
        clauses.lastUpdated?.let { module.revisions += it }
        module.revisions += clauses.revisions
        if (macro == "MODULE-IDENTITY") module.isSmiV2 = true
        if (!reader.peek().isSymbol("{")) {
            reader.skip()
            return
        }
        module.values += clauses.toValue(name, macro, reader.oidValue(), line)
    }

    private fun parseTypeAssignment(module: ModuleBuilder, name: String, line: Int) {
        if (reader.peek().isSymbol("{")) {
            module.values +=
                MibDefinition.Value(name, OBJECT_IDENTIFIER, reader.oidValue(), line = line)
            return
        }
        if (!reader.takeIfWord("TEXTUAL-CONVENTION")) {
            module.types[name] = MibDefinition.Type(name, reader.syntax(), line = line)
            return
        }
        val clauses = Clauses()
        while (clauses.syntax == null) {
            if (reader.isAtEnd || isStatementStart()) reader.fail("'$name' has no SYNTAX.")
            parseClause(clauses)
        }
        module.types[name] = MibDefinition.Type(name, clauses.syntax!!, clauses.displayHint, line)
    }

    private fun macroName(): String {
        if (reader.peek().isWord("OBJECT") && reader.peek(1).isWord("IDENTIFIER")) {
            reader.skip(2)
            return OBJECT_IDENTIFIER
        }
        return reader.word()
    }

    private fun parseClause(clauses: Clauses) {
        val keyword = reader.word()
        when (keyword) {
            "SYNTAX" -> clauses.syntax = reader.syntax()
            "WRITE-SYNTAX" -> reader.syntax()
            "UNITS" -> clauses.units = reader.string().intern()
            "MAX-ACCESS",
            "ACCESS" -> clauses.access = reader.word().intern()
            "STATUS" -> reader.word()
            "DESCRIPTION" -> reader.string().let { if (keepsDescriptions) clauses.describe(it) }
            "DISPLAY-HINT" -> clauses.displayHint = reader.string()
            "LAST-UPDATED" -> clauses.lastUpdated = reader.string()
            "REVISION" -> clauses.revisions += reader.string()
            "INDEX" -> parseIndex(clauses)
            "AUGMENTS" -> clauses.augments = reader.nameList().firstOrNull()
            else -> skipClauseValue()
        }
    }

    private fun parseIndex(clauses: Clauses) {
        reader.expectSymbol("{")
        while (!reader.isAtEnd && !reader.takeIfSymbol("}")) {
            val token = reader.take()
            when {
                token.isWord("IMPLIED") -> clauses.isLastIndexImplied = true
                token.kind == SmiToken.Kind.WORD -> {
                    clauses.index += token.text
                    if (!reader.peek().isSymbol("}")) clauses.isLastIndexImplied = false
                }
            }
        }
    }

    private fun skipClauseValue() {
        val next = reader.peek()
        when {
            next.isSymbol("{") || next.isSymbol("(") -> reader.skipBalanced()
            next.kind == SmiToken.Kind.STRING || next.kind == SmiToken.Kind.NUMBER -> reader.skip()
            next.kind == SmiToken.Kind.WORD && !isKeyword(next.text) && !isDefinitionStart() ->
                reader.skip()
        }
    }

    private fun isStatementStart(): Boolean {
        val token = reader.peek()
        if (token.kind != SmiToken.Kind.WORD) return false
        if (token.text in SECTION_WORDS) return true
        return reader.peek(1).isSymbol("::=") || isDefinitionStart()
    }

    private fun isStatementStartInClauses(): Boolean =
        isStatementStart() && !isKeyword(reader.peek().text)

    private fun isDefinitionStart(): Boolean {
        val next = reader.peek(1)
        if (next.isWord("MACRO")) return true
        if (isKeyword(reader.peek().text)) return false
        return next.text in VALUE_MACROS ||
            (next.isWord("OBJECT") && reader.peek(2).isWord("IDENTIFIER"))
    }

    private fun isKeyword(text: String): Boolean =
        text.first().isUpperCase() && text.all { it.isUpperCase() || it.isDigit() || it == '-' }

    private fun problem(line: Int, message: String) {
        problems += MibProblem(source, line, message)
    }

    private class Clauses {
        var syntax: MibSyntax? = null
        var units: String? = null
        var description: String? = null
        var access: String? = null
        var displayHint: String? = null
        var lastUpdated: String? = null
        val revisions = mutableListOf<String>()
        val index = mutableListOf<String>()
        var isLastIndexImplied = false
        var augments: String? = null

        fun describe(text: String) {
            if (description == null) description = text.trimIndent().trim()
        }

        fun toValue(name: String, macro: String, oid: List<MibDefinition.OidComponent>, line: Int) =
            MibDefinition.Value(
                name,
                macro,
                oid,
                syntax,
                units,
                access,
                index.toList(),
                isLastIndexImplied,
                augments,
                line,
                description,
            )
    }

    private class ModuleBuilder(val name: String) {
        val imports = mutableMapOf<String, String>()
        val values = mutableListOf<MibDefinition.Value>()
        val types = mutableMapOf<String, MibDefinition.Type>()
        val revisions = mutableListOf<String>()
        var isSmiV2 = false

        fun build(source: String, problems: List<MibProblem>) =
            MibModule(
                name,
                source,
                imports.toMap(),
                values.toList(),
                types.toMap(),
                revisions.maxOfOrNull { normalizedRevision(it) }.orEmpty(),
                isSmiV2 || name.startsWith("SNMPv2-") || imports.values.any { it == "SNMPv2-SMI" },
                problems,
            )

        private fun normalizedRevision(revision: String): String =
            if (revision.length == 11) "19$revision" else revision
    }

    data class Result(val modules: List<MibModule>, val problems: List<MibProblem>)

    private companion object {
        const val OBJECT_IDENTIFIER = "OBJECT IDENTIFIER"
        val SECTION_WORDS = setOf("IMPORTS", "EXPORTS", "END")
        val MODULE_ALIASES =
            mapOf(
                "RFC-1213" to "RFC1213-MIB",
                "RFC1158-MIB" to "RFC1213-MIB",
                "RFC1156-MIB" to "RFC1213-MIB",
                "RFC1066-MIB" to "RFC1213-MIB",
                "RFC1065-SMI" to "RFC1155-SMI",
            )
        val VALUE_MACROS =
            setOf(
                "OBJECT-TYPE",
                "MODULE-IDENTITY",
                "OBJECT-IDENTITY",
                "NOTIFICATION-TYPE",
                "TRAP-TYPE",
                "OBJECT-GROUP",
                "NOTIFICATION-GROUP",
                "MODULE-COMPLIANCE",
                "AGENT-CAPABILITIES",
            )
    }
}
