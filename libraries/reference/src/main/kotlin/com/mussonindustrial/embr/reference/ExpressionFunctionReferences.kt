package com.mussonindustrial.embr.reference

import com.mussonindustrial.embr.common.IgnitionScope
import com.mussonindustrial.embr.common.expressions.ExpressionFunction
import com.mussonindustrial.embr.common.expressions.ExpressionFunctions
import java.util.Locale
import java.util.MissingResourceException
import java.util.ResourceBundle

fun ClassLoader.findExpressionFunctionReferences(
    classNames: List<String>,
): List<ExpressionFunctionReference> {
    return classNames
        .mapNotNull { this.loadObject<ExpressionFunctions>(it) }
        .flatMap { it.all }
        .map { it.toReference(this) }
        .sortedBy { it.name }
}

private fun ExpressionFunction.toReference(loader: ClassLoader): ExpressionFunctionReference {
    val bundle = ResourceBundle.getBundle(docs.path, Locale.ROOT, loader)
    return ExpressionFunctionReference(
        name = name,
        category = category,
        arguments = arguments,
        description = bundle.find("$name.desc"),
        parameters =
            parameters.map { ExpressionParameterReference(it, bundle.find("$name.param.$it")) },
        returns = bundle.find("$name.returns"),
        scopes = scopes.sorted().map(IgnitionScope::label),
    )
}

private fun ResourceBundle.find(key: String): String? {
    return try {
        this.getString(key)
    } catch (e: MissingResourceException) {
        null
    }
}
