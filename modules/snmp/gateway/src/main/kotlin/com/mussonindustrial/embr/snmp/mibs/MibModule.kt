package com.mussonindustrial.embr.snmp.mibs

data class MibModule(
    val name: String,
    val source: String,
    val imports: Map<String, String>,
    val values: List<MibDefinition.Value>,
    val types: Map<String, MibDefinition.Type>,
    val revision: String,
    val isSmiV2: Boolean,
    val problems: List<MibProblem>,
)
