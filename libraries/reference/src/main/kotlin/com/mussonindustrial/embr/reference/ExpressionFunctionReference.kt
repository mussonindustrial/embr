package com.mussonindustrial.embr.reference

data class ExpressionFunctionReference(
    val name: String,
    val category: String,
    val arguments: String,
    val description: String?,
    val parameters: List<ExpressionParameterReference>,
    val returns: String?,
    val scopes: List<String>,
)
