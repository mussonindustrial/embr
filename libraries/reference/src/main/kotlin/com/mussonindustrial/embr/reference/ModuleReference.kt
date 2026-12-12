package com.mussonindustrial.embr.reference

import com.inductiveautomation.ignition.common.gson.JsonElement

const val REFERENCE_FORMAT_VERSION = 2

data class ModuleReference(
    val formatVersion: Int,
    val module: ModuleInfo,
    val components: List<ComponentReference>,
    val scriptModules: List<ScriptModuleReference>,
    val expressionFunctions: List<ExpressionFunctionReference>,
    val javascript: JsonElement?,
)
