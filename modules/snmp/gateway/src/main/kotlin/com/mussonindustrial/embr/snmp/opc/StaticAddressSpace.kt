package com.mussonindustrial.embr.snmp.opc

import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceContext
import org.eclipse.milo.opcua.sdk.server.AddressSpace
import org.eclipse.milo.opcua.sdk.server.AddressSpaceComposite
import org.eclipse.milo.opcua.sdk.server.AddressSpaceFilter
import org.eclipse.milo.opcua.sdk.server.Lifecycle
import org.eclipse.milo.opcua.sdk.server.ManagedAddressSpaceFragmentWithLifecycle
import org.eclipse.milo.opcua.sdk.server.OpcUaServer
import org.eclipse.milo.opcua.sdk.server.SimpleAddressSpaceFilter
import org.eclipse.milo.opcua.sdk.server.items.DataItem
import org.eclipse.milo.opcua.sdk.server.items.MonitoredItem
import org.eclipse.milo.opcua.sdk.server.util.SubscriptionModel
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.QualifiedName
import org.eclipse.milo.opcua.stack.core.types.structured.ViewDescription

class StaticAddressSpace(
    val deviceContext: DeviceContext,
    composite: AddressSpaceComposite,
    private val nodes: SnmpAgentStaticNodes,
) :
    ManagedAddressSpaceFragmentWithLifecycle(deviceContext.server, composite),
    Lifecycle,
    DeviceContext by deviceContext {

    private val filter = SimpleAddressSpaceFilter.create { nodeManager.containsNode(it) }
    private val subscriptionModel = SubscriptionModel(deviceContext.server, this)

    init {
        lifecycleManager.addLifecycle(subscriptionModel)
        lifecycleManager.addStartupTask { with(nodes) { addNodes() } }
        lifecycleManager.addShutdownTask {
            nodeManager.nodes.forEach { nodeManager.removeNode(it) }
        }
    }

    override fun browse(
        context: AddressSpace.BrowseContext,
        view: ViewDescription,
        nodeIds: List<NodeId>,
    ): List<AddressSpace.ReferenceResult> = nodeIds.map { nodeId ->
        val extra = with(nodes) { extraReferences(nodeId) }
        AddressSpace.ReferenceResult.of(nodeManager.getReferences(nodeId) + extra)
    }

    override fun getFilter(): AddressSpaceFilter = filter

    override fun onDataItemsCreated(items: List<DataItem>) =
        subscriptionModel.onDataItemsCreated(items)

    override fun onDataItemsModified(items: List<DataItem>) =
        subscriptionModel.onDataItemsModified(items)

    override fun onDataItemsDeleted(items: List<DataItem>) =
        subscriptionModel.onDataItemsDeleted(items)

    override fun onMonitoringModeChanged(items: List<MonitoredItem>) =
        subscriptionModel.onMonitoringModeChanged(items)

    override fun getDeviceNodeId(): NodeId = super.getDeviceNodeId()

    override fun getServer(): OpcUaServer = super.getServer()

    override fun nodeId(id: Any): NodeId = super.nodeId(id)

    override fun qualifiedName(name: String): QualifiedName = super.qualifiedName(name)
}
