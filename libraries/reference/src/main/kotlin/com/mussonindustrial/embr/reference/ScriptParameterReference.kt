package com.mussonindustrial.embr.reference

data class ScriptParameterReference(
    val name: String,
    val type: String?,
    val description: String?,
    val optional: Boolean,
    val default: String?,
)
