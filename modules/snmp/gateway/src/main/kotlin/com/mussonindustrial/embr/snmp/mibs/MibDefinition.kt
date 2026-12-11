package com.mussonindustrial.embr.snmp.mibs

sealed interface MibDefinition {
    val name: String
    val line: Int

    data class Value(
        override val name: String,
        val macro: String,
        val oid: List<OidComponent>,
        val syntax: MibSyntax? = null,
        val units: String? = null,
        val access: String? = null,
        val index: List<String> = emptyList(),
        val isLastIndexImplied: Boolean = false,
        val augments: String? = null,
        override val line: Int = 0,
        val description: String? = null,
    ) : MibDefinition

    data class Type(
        override val name: String,
        val syntax: MibSyntax,
        val displayHint: String? = null,
        override val line: Int = 0,
    ) : MibDefinition

    data class OidComponent(val name: String?, val number: Long?)
}
