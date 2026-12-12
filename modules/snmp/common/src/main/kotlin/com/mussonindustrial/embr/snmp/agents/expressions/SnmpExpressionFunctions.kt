package com.mussonindustrial.embr.snmp.agents.expressions

import com.mussonindustrial.embr.common.IgnitionScope
import com.mussonindustrial.embr.common.docs.DocBundle
import com.mussonindustrial.embr.common.expressions.ExpressionFunction
import com.mussonindustrial.embr.common.expressions.ExpressionFunctions

object SnmpExpressionFunctions : ExpressionFunctions {
    private const val CATEGORY = "SNMP"
    private val docs =
        DocBundle(
            "SnmpExpressionFunctions",
            SnmpExpressionFunctions::class.java.name.replace('.', '/'),
        )

    val read =
        ExpressionFunction(
            name = "snmpRead",
            category = CATEGORY,
            arguments = "agent, oid1, [oid2, ...]",
            parameters = listOf("agent", "oid"),
            function = SnmpAgentReadExpressionFunction::class,
            scopes = IgnitionScope.ALL,
            docs = docs,
        )

    val readTable =
        ExpressionFunction(
            name = "snmpReadTable",
            category = CATEGORY,
            arguments = "agent, column1, [column2, ...]",
            parameters = listOf("agent", "column"),
            function = SnmpAgentReadTableExpressionFunction::class,
            scopes = IgnitionScope.ALL,
            docs = docs,
        )

    val walk =
        ExpressionFunction(
            name = "snmpWalk",
            category = CATEGORY,
            arguments = "agent, oid1, [oid2, ...]",
            parameters = listOf("agent", "oid"),
            function = SnmpAgentWalkExpressionFunction::class,
            scopes = IgnitionScope.ALL,
            docs = docs,
        )

    override val all = listOf(read, readTable, walk)
}
