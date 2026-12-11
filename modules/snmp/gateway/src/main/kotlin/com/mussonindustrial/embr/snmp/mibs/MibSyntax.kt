package com.mussonindustrial.embr.snmp.mibs

data class MibSyntax(
    val type: String,
    val enums: Map<Long, String> = emptyMap(),
    val entryType: String? = null,
)
