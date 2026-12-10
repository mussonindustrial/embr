package com.mussonindustrial.embr.common.scripting

import com.mussonindustrial.embr.common.IgnitionScope
import com.mussonindustrial.embr.common.docs.DocBundle
import kotlin.reflect.KClass

data class ScriptModule(
    val path: String,
    val functions: KClass<*>,
    val scopes: Set<IgnitionScope>,
    val docs: DocBundle,
    val overloads: List<PyArgOverload<*>> = emptyList(),
)
