package com.mussonindustrial.embr.common.scripting

import kotlin.reflect.KClass

data class ScriptModule(
    val path: String,
    val functions: KClass<*>,
    val scopes: Set<ScriptScope>,
    val docs: ScriptDocBundle,
)
