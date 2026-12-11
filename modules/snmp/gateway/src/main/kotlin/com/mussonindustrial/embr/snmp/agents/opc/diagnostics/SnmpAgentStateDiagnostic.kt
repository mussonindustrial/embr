package com.mussonindustrial.embr.snmp.agents.opc.diagnostics

import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentStateKey
import org.eclipse.milo.opcua.stack.core.NodeIds
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned.uint

class SnmpAgentStateDiagnostic
private constructor(
    val key: SnmpAgentStateKey,
    val nodeName: String,
    val dataType: NodeId,
) {
    fun variantValueOf(value: Any?): Any? =
        if (dataType == NodeIds.UInt32) uint((value as Number).toLong()) else value

    companion object {
        fun of(key: SnmpAgentStateKey): SnmpAgentStateDiagnostic? =
            when (key) {
                SnmpAgentStateKey.MAX_REQUEST_SIZE -> count(key, "MaxRequestPduSize")
                SnmpAgentStateKey.MAX_RESPONSE_SIZE -> count(key, "MaxResponsePduSize")
                SnmpAgentStateKey.MAX_BINDINGS -> count(key, "MaxBindingsPerRequest")
                SnmpAgentStateKey.GETBULK ->
                    SnmpAgentStateDiagnostic(key, "SupportsGetBulk", NodeIds.Boolean)
                SnmpAgentStateKey.MAX_REPETITIONS -> count(key, "MaxBulkRepetitions")
                SnmpAgentStateKey.QUARANTINE -> count(key, "QuarantinedOids")
                SnmpAgentStateKey.CONNECTION -> null
                SnmpAgentStateKey.REQUESTS_IN_FLIGHT -> count(key, "MaxRequestsInFlight")
                SnmpAgentStateKey.DATA_TYPES -> count(key, "ObjectModelSize")
            }

        private fun count(key: SnmpAgentStateKey, nodeName: String) =
            SnmpAgentStateDiagnostic(key, nodeName, NodeIds.UInt32)
    }
}
