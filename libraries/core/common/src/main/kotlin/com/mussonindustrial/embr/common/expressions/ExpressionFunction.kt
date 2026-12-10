package com.mussonindustrial.embr.common.expressions

import com.inductiveautomation.ignition.common.expressions.functions.Function
import com.mussonindustrial.embr.common.IgnitionScope
import com.mussonindustrial.embr.common.docs.DocBundle
import kotlin.reflect.KClass

data class ExpressionFunction(
    val name: String,
    val category: String,
    val arguments: String,
    val parameters: List<String>,
    val function: KClass<out Function>,
    val scopes: Set<IgnitionScope>,
    val docs: DocBundle,
)
