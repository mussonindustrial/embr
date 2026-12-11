package com.mussonindustrial.embr.snmp.mibs

data class SmiToken(val kind: Kind, val text: String, val line: Int) {

    fun isSymbol(symbol: String): Boolean = kind == Kind.SYMBOL && text == symbol

    fun isWord(word: String): Boolean = kind == Kind.WORD && text == word

    enum class Kind {
        WORD,
        NUMBER,
        STRING,
        BINARY,
        SYMBOL,
    }
}
