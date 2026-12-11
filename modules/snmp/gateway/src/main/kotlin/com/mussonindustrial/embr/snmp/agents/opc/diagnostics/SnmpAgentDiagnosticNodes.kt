package com.mussonindustrial.embr.snmp.agents.opc.diagnostics

import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentStateKey
import com.mussonindustrial.embr.snmp.opc.SnmpAgentStaticNodes
import com.mussonindustrial.embr.snmp.opc.StaticAddressSpace
import com.mussonindustrial.embr.snmp.opc.addComponentOf
import com.mussonindustrial.embr.snmp.opc.addNode
import com.mussonindustrial.embr.snmp.opc.addPropertyOf
import org.eclipse.milo.opcua.sdk.core.ValueRanks
import org.eclipse.milo.opcua.sdk.server.nodes.UaObjectNode
import org.eclipse.milo.opcua.sdk.server.nodes.UaVariableNode
import org.eclipse.milo.opcua.sdk.server.nodes.filters.AttributeFilters
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UInteger

class SnmpAgentDiagnosticNodes(private val device: SnmpAgentDevice) : SnmpAgentStaticNodes {

    override fun StaticAddressSpace.addNodes() {
        val folder = addFolder()
        SnmpAgentDiagnostic.entries.forEach {
            addVariable(folder, it.nodeName, it.dataType, it.valueRank) { it.read(device) }
        }
        SnmpAgentStateKey.entries
            .mapNotNull { SnmpAgentStateDiagnostic.of(it) }
            .forEach { state ->
                addVariable(folder, state.nodeName, state.dataType, ValueRanks.Scalar) {
                    state.variantValueOf(device.diagnostics.stateOf(state.key))
                }
            }
    }

    private fun StaticAddressSpace.addFolder(): NodeId =
        UaObjectNode(
                nodeContext,
                nodeId(FOLDER),
                qualifiedName(FOLDER),
                LocalizedText.english(FOLDER),
                LocalizedText.NULL_VALUE,
                UInteger.MIN,
                UInteger.MIN,
            )
            .apply {
                addNode(nodeManager)
                addComponentOf(deviceNodeId.expanded())
            }
            .nodeId

    private fun StaticAddressSpace.addVariable(
        folder: NodeId,
        name: String,
        dataType: NodeId,
        valueRank: Int,
        read: () -> Any?,
    ) {
        UaVariableNode(
                nodeContext,
                nodeId("$FOLDER/$name"),
                qualifiedName(name),
                LocalizedText.english(name),
                LocalizedText.english(name),
                UInteger.MIN,
                UInteger.MIN,
            )
            .apply {
                addNode(nodeManager)
                setDataType(dataType)
                setValueRank(valueRank)
                if (valueRank == ValueRanks.OneDimension) setArrayDimensions(arrayOf(UInteger.MIN))
                addPropertyOf(folder.expanded())
                filterChain.addLast(AttributeFilters.getValue { DataValue(Variant(read())) })
            }
    }

    private companion object {
        const val FOLDER = "Diagnostics"
    }
}
