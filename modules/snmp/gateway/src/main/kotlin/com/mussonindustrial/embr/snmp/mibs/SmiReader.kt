package com.mussonindustrial.embr.snmp.mibs

class SmiReader(private val lexer: SmiLexer) {

    private val lookahead = ArrayDeque<SmiToken>()
    private var lastLine = 0

    var position = 0
        private set

    val isAtEnd: Boolean
        get() = peek() === END_OF_INPUT

    val line: Int
        get() = peek().takeIf { it !== END_OF_INPUT }?.line ?: lastLine

    fun peek(offset: Int = 0): SmiToken {
        while (lookahead.size <= offset) lookahead.addLast(lexer.next() ?: return END_OF_INPUT)
        return lookahead[offset]
    }

    fun take(): SmiToken {
        val token = peek()
        if (token !== END_OF_INPUT) skip()
        return token
    }

    fun skip(count: Int = 1) {
        repeat(count) {
            if (peek() === END_OF_INPUT) return
            lastLine = lookahead.removeFirst().line
            position++
        }
    }

    fun takeIfWord(word: String): Boolean = peek().isWord(word).also { if (it) skip() }

    fun takeIfSymbol(symbol: String): Boolean = peek().isSymbol(symbol).also { if (it) skip() }

    fun word(): String {
        val token = take()
        if (token.kind != SmiToken.Kind.WORD) fail("Expected a name but found '${token.text}'.")
        return token.text
    }

    fun string(): String {
        val token = take()
        if (token.kind != SmiToken.Kind.STRING)
            fail("Expected a quoted string but found '${token.text}'.")
        return token.text
    }

    fun expectSymbol(symbol: String) {
        if (!takeIfSymbol(symbol)) fail("Expected '$symbol' but found '${peek().text}'.")
    }

    fun expectWord(word: String) {
        if (!takeIfWord(word)) fail("Expected '$word' but found '${peek().text}'.")
    }

    fun skipBalanced() {
        val open = take().text
        val close = CLOSING[open] ?: return
        var depth = 1
        while (!isAtEnd && depth > 0) {
            val token = take()
            if (token.isSymbol(open)) depth++
            if (token.isSymbol(close)) depth--
        }
    }

    fun skipPast(symbol: String) {
        while (!isAtEnd && !take().isSymbol(symbol)) continue
    }

    fun syntax(): MibSyntax {
        if (peek().isSymbol("[")) skipBalanced()
        while (takeIfWord("IMPLICIT") || takeIfWord("EXPLICIT")) continue
        if (takeIfWord("SEQUENCE")) {
            if (takeIfWord("OF")) return MibSyntax(SEQUENCE_OF, entryType = typeName())
            skipBalanced()
            return MibSyntax(SEQUENCE)
        }
        if (takeIfWord("CHOICE")) {
            skipBalanced()
            return MibSyntax(CHOICE)
        }
        val type = typeName()
        val enums = if (peek().isSymbol("{")) namedNumbers() else emptyMap()
        while (peek().isSymbol("(")) skipBalanced()
        return MibSyntax(type, enums)
    }

    fun oidValue(): List<MibDefinition.OidComponent> {
        expectSymbol("{")
        val components = mutableListOf<MibDefinition.OidComponent>()
        while (!isAtEnd && !takeIfSymbol("}")) {
            val token = take()
            when (token.kind) {
                SmiToken.Kind.NUMBER ->
                    components += MibDefinition.OidComponent(null, token.text.toLong())
                SmiToken.Kind.WORD -> components += namedComponent(token.text)
                else -> fail("Unexpected '${token.text}' in an OID value.")
            }
        }
        return components
    }

    fun nameList(): List<String> {
        expectSymbol("{")
        val names = mutableListOf<String>()
        while (!isAtEnd && !takeIfSymbol("}")) {
            val token = take()
            if (token.kind == SmiToken.Kind.WORD) names += token.text
        }
        return names
    }

    fun fail(message: String): Nothing = throw SmiSyntaxError(message, line)

    private fun namedComponent(name: String): MibDefinition.OidComponent {
        if (takeIfSymbol(".")) return namedComponent(word())
        if (!takeIfSymbol("(")) return MibDefinition.OidComponent(name, null)
        val number = take().text.toLongOrNull() ?: fail("Expected a number after '$name('.")
        expectSymbol(")")
        return MibDefinition.OidComponent(name, number)
    }

    private fun typeName(): String {
        val first = word()
        val second = TWO_WORD_TYPES[first]
        if (second != null && takeIfWord(second)) return "$first $second"
        if (takeIfSymbol(".")) return word()
        return first
    }

    private fun namedNumbers(): Map<Long, String> {
        expectSymbol("{")
        val values = linkedMapOf<Long, String>()
        while (!isAtEnd && !takeIfSymbol("}")) {
            val token = take()
            if (token.kind != SmiToken.Kind.WORD || !takeIfSymbol("(")) continue
            val sign = if (takeIfSymbol("-")) -1 else 1
            val number = take().text.toLongOrNull()
            takeIfSymbol(")")
            if (number != null) values[sign * number] = token.text
        }
        return values
    }

    class SmiSyntaxError(message: String, val line: Int) : Exception(message)

    companion object {
        const val SEQUENCE_OF = "SEQUENCE OF"
        const val SEQUENCE = "SEQUENCE"
        const val CHOICE = "CHOICE"
        private val END_OF_INPUT = SmiToken(SmiToken.Kind.SYMBOL, "<end of file>", 0)
        private val CLOSING = mapOf("{" to "}", "(" to ")", "[" to "]")
        private val TWO_WORD_TYPES =
            mapOf("OCTET" to "STRING", "OBJECT" to "IDENTIFIER", "BIT" to "STRING")
    }
}
