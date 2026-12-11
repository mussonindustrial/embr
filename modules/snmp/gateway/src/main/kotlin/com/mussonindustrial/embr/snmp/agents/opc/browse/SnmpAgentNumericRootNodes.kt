package com.mussonindustrial.embr.snmp.agents.opc.browse

import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.opc.SnmpAgentStaticNodes
import com.mussonindustrial.embr.snmp.opc.StaticAddressSpace
import com.mussonindustrial.embr.snmp.opc.addComponentOf
import com.mussonindustrial.embr.snmp.opc.addNode
import com.mussonindustrial.embr.snmp.opc.organizes
import org.eclipse.milo.opcua.sdk.core.Reference
import org.eclipse.milo.opcua.sdk.server.nodes.UaFolderNode
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId

class SnmpAgentNumericRootNodes(private val device: SnmpAgentDevice) : SnmpAgentStaticNodes {

    override fun StaticAddressSpace.addNodes() {
        UaFolderNode(nodeContext, nodeId(ROOT), qualifiedName(ROOT), LocalizedText.english(ROOT))
            .apply {
                addNode(nodeManager)
                addComponentOf(deviceNodeId.expanded())
            }
    }

    override fun StaticAddressSpace.extraReferences(nodeId: NodeId): List<Reference> {
        if (nodeId != nodeId(ROOT)) return emptyList()
        return device.discovery.browse(Oid.ROOT).map {
            nodeId.organizes(nodeId(it.oid.numeric).expanded())
        }
    }

    companion object {
        const val ROOT = "Numeric"
    }
}
