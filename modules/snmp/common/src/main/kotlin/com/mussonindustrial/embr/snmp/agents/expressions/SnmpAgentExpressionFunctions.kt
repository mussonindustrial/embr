package com.mussonindustrial.embr.snmp.agents.expressions

import com.inductiveautomation.ignition.common.expressions.ExpressionFunctionManager
import com.mussonindustrial.embr.common.IgnitionScope
import com.mussonindustrial.embr.common.expressions.addFunction
import com.mussonindustrial.embr.snmp.agents.scripting.SnmpAgentScriptModule
import com.mussonindustrial.embr.snmp.scripting.SnmpScriptMethodExecutor

class SnmpAgentExpressionFunctions(
    val methods: SnmpAgentScriptModule.Methods,
    val executor: SnmpScriptMethodExecutor,
) {
    fun configureFactory(factory: ExpressionFunctionManager, scope: IgnitionScope) {
        factory.addFunction(
            SnmpExpressionFunctions.read,
            SnmpAgentReadExpressionFunction(methods.read, executor),
            scope,
        )
        factory.addFunction(
            SnmpExpressionFunctions.readTable,
            SnmpAgentReadTableExpressionFunction(methods.readTable, executor),
            scope,
        )
        factory.addFunction(
            SnmpExpressionFunctions.walk,
            SnmpAgentWalkExpressionFunction(methods.walk, executor),
            scope,
        )
    }
}
