package com.mussonindustrial.embr.reference

const val REFERENCE_FORMAT_VERSION = 2

data class ModuleReference(
    val formatVersion: Int,
    val module: ModuleInfo,
    val components: List<ComponentReference>,
    val scriptModules: List<ScriptModuleReference>,
    val expressionFunctions: List<ExpressionFunctionReference>,
)
