package com.mussonindustrial.embr.reference

data class ScriptFunctionReference(
    val name: String,
    val description: String?,
    val parameters: List<ScriptParameterReference>,
    val overloads: List<List<String>>,
    val returns: ScriptReturnReference?,
    val deprecation: String?,
)
