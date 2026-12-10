package com.mussonindustrial.embr.snmp.agents.opc.browse

import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.opc.DeviceContextManagedAddressSpaceFragment
import com.mussonindustrial.embr.snmp.opc.addComponentOf
import com.mussonindustrial.embr.snmp.opc.addNode
import com.mussonindustrial.embr.snmp.opc.organizes
import com.mussonindustrial.embr.snmp.opc.removeAllNodes
import org.eclipse.milo.opcua.sdk.server.AddressSpace
import org.eclipse.milo.opcua.sdk.server.AddressSpaceComposite
import org.eclipse.milo.opcua.sdk.server.nodes.UaFolderNode
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.structured.ViewDescription
import org.snmp4j.smi.OID

class OidTreeRootAddressSpace(val device: SnmpAgentDevice, composite: AddressSpaceComposite) :
    DeviceContextManagedAddressSpaceFragment(device.context.deviceContext, composite) {

    private val rootNodeId = nodeId(ROOT)

    init {
        lifecycleManager.addStartupTask { addNodes() }
        lifecycleManager.addShutdownTask { nodeManager.removeAllNodes() }
    }

    private fun addNodes() {
        UaFolderNode(nodeContext, rootNodeId, qualifiedName(ROOT), LocalizedText.english(ROOT))
            .apply {
                addNode(nodeManager)
                addComponentOf(deviceNodeId.expanded())
            }
    }

    override fun browse(
        context: AddressSpace.BrowseContext,
        view: ViewDescription,
        nodeIds: List<NodeId>,
    ): List<AddressSpace.ReferenceResult> = nodeIds.map { nodeId ->
        val references = nodeManager.getReferences(nodeId).toMutableList()
        if (nodeId == rootNodeId) {
            device.discovery.browse(OID()).forEach {
                references += nodeId.organizes(nodeId(it.oid.toDottedString()).expanded())
            }
        }
        AddressSpace.ReferenceResult.of(references)
    }

    companion object {
        const val ROOT = "Numeric"
    }
}
