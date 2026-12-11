package com.mussonindustrial.embr.snmp.agents.opc.browse

import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.opc.StaticAddressSpace
import com.mussonindustrial.embr.snmp.opc.addComponentOf
import com.mussonindustrial.embr.snmp.opc.addNode
import com.mussonindustrial.embr.snmp.opc.organizes
import org.eclipse.milo.opcua.sdk.server.AddressSpace
import org.eclipse.milo.opcua.sdk.server.AddressSpaceComposite
import org.eclipse.milo.opcua.sdk.server.nodes.UaFolderNode
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.structured.ViewDescription

class OidTreeRootAddressSpace(val device: SnmpAgentDevice, composite: AddressSpaceComposite) :
    StaticAddressSpace(device.context.deviceContext, composite) {

    private val roots = OidNaming.entries.associateBy { nodeId(it.folderName) }

    override fun addNodes() {
        roots.forEach { (nodeId, naming) ->
            UaFolderNode(
                    nodeContext,
                    nodeId,
                    qualifiedName(naming.folderName),
                    LocalizedText.english(naming.folderName),
                )
                .apply {
                    addNode(nodeManager)
                    addComponentOf(deviceNodeId.expanded())
                }
        }
    }

    override fun browse(
        context: AddressSpace.BrowseContext,
        view: ViewDescription,
        nodeIds: List<NodeId>,
    ): List<AddressSpace.ReferenceResult> = nodeIds.map { nodeId ->
        val references = nodeManager.getReferences(nodeId).toMutableList()
        roots[nodeId]?.let { naming ->
            device.discovery.browse(Oid.ROOT).forEach {
                references +=
                    nodeId.organizes(nodeId(naming.nameOf(it.oid, device.mibs)).expanded())
            }
        }
        AddressSpace.ReferenceResult.of(references)
    }
}
