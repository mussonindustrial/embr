package com.mussonindustrial.embr.reference

data class ScriptModuleReference(
    val path: String,
    val scopes: List<String>,
    val functions: List<ScriptFunctionReference>,
)
