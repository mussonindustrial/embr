package com.mussonindustrial.embr.thermo.expressions

import com.mussonindustrial.embr.common.IgnitionScope
import com.mussonindustrial.embr.common.docs.DocBundle
import com.mussonindustrial.embr.common.expressions.ExpressionFunction
import com.mussonindustrial.embr.common.expressions.ExpressionFunctions

object ThermoExpressionFunctions : ExpressionFunctions {
    private val docs =
        DocBundle(
            "ThermoExpressionFunctions",
            ThermoExpressionFunctions::class.java.name.replace('.', '/'),
        )

    val if97 =
        ExpressionFunction(
            name = "if97",
            category = "Thermo",
            arguments = "property, [[parameter], [value]...]",
            parameters = listOf("property", "parameter", "value"),
            function = IF97ExpressionFunction::class,
            scopes = IgnitionScope.ALL,
            docs = docs,
        )

    override val all = listOf(if97)
}
