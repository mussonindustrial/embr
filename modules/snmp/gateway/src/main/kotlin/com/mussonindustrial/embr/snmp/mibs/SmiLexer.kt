package com.mussonindustrial.embr.snmp.mibs

class SmiLexer(private val text: String) {

    private var position = 0
    private var line = 1

    fun next(): SmiToken? {
        skipSpaceAndComments()
        return if (position >= text.length) null else nextToken()
    }

    private fun nextToken(): SmiToken {
        val char = text[position]
        return when {
            char == '"' -> quoted()
            char == '\'' -> binary()
            char.isDigit() -> number()
            char.isLetter() -> word()
            text.startsWith("::=", position) -> symbol(3)
            text.startsWith("...", position) -> symbol(3)
            text.startsWith("..", position) -> symbol(2)
            else -> symbol(1)
        }
    }

    private fun skipSpaceAndComments() {
        while (position < text.length) {
            val char = text[position]
            when {
                char == '\n' -> {
                    line++
                    position++
                }
                char.isWhitespace() -> position++
                text.startsWith("--", position) -> skipComment()
                else -> return
            }
        }
    }

    private fun skipComment() {
        position += 2
        while (position < text.length && text[position] != '\n') {
            if (text.startsWith("--", position)) {
                position += 2
                return
            }
            position++
        }
    }

    private fun quoted(): SmiToken {
        val startLine = line
        val value = StringBuilder()
        position++
        while (position < text.length) {
            val char = text[position]
            if (char == '"') {
                if (text.startsWith("\"\"", position)) {
                    value.append('"')
                    position += 2
                    continue
                }
                position++
                break
            }
            if (char == '\n') line++
            value.append(char)
            position++
        }
        return SmiToken(SmiToken.Kind.STRING, value.toString(), startLine)
    }

    private fun binary(): SmiToken {
        val start = ++position
        while (position < text.length && text[position] != '\'') position++
        val value = text.substring(start, minOf(position, text.length))
        position++
        val radix = text.getOrNull(position)?.takeIf { it.isLetter() }
        if (radix != null) position++
        return SmiToken(SmiToken.Kind.BINARY, "$value${radix ?: ""}", line)
    }

    private fun number(): SmiToken {
        val start = position
        while (position < text.length && text[position].isDigit()) position++
        return SmiToken(SmiToken.Kind.NUMBER, text.substring(start, position), line)
    }

    private fun word(): SmiToken {
        val start = position
        while (position < text.length && isWordChar(position)) position++
        return SmiToken(SmiToken.Kind.WORD, text.substring(start, position), line)
    }

    private fun isWordChar(at: Int): Boolean {
        val char = text[at]
        if (char.isLetterOrDigit() || char == '_') return true
        return char == '-' && text.getOrNull(at + 1)?.let { it.isLetterOrDigit() } == true
    }

    private fun symbol(length: Int): SmiToken {
        val token =
            SmiToken(SmiToken.Kind.SYMBOL, text.substring(position, position + length), line)
        position += length
        return token
    }
}
