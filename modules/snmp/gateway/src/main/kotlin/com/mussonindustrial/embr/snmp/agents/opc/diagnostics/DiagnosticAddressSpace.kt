package com.mussonindustrial.embr.snmp.agents.opc.diagnostics

import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.opc.StaticAddressSpace
import com.mussonindustrial.embr.snmp.opc.addComponentOf
import com.mussonindustrial.embr.snmp.opc.addNode
import com.mussonindustrial.embr.snmp.opc.addPropertyOf
import org.eclipse.milo.opcua.sdk.server.AddressSpaceComposite
import org.eclipse.milo.opcua.sdk.server.nodes.UaObjectNode
import org.eclipse.milo.opcua.sdk.server.nodes.UaVariableNode
import org.eclipse.milo.opcua.sdk.server.nodes.filters.AttributeFilters
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UInteger

class DiagnosticAddressSpace(val device: SnmpAgentDevice, composite: AddressSpaceComposite) :
    StaticAddressSpace(device.context.deviceContext, composite) {

    override fun addNodes() {
        val folder = addFolder()
        SnmpAgentDiagnostic.entries.forEach { addDiagnostic(folder, it) }
    }

    private fun addFolder(): NodeId =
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

    private fun addDiagnostic(folder: NodeId, diagnostic: SnmpAgentDiagnostic) {
        val name = diagnostic.nodeName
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
                setDataType(diagnostic.dataType)
                addPropertyOf(folder.expanded())
                filterChain.addLast(
                    AttributeFilters.getValue { DataValue(Variant(diagnostic.read(device))) },
                )
            }
    }

    private companion object {
        const val FOLDER = "Diagnostics"
    }
}
