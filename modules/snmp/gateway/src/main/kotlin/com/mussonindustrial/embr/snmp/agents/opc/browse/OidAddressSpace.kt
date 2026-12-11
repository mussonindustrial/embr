package com.mussonindustrial.embr.snmp.agents.opc.browse

import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceContext
import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEventBus
import com.mussonindustrial.embr.snmp.agents.objects.ObjectModel
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestUrgency
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.opc.types.toDataValue
import com.mussonindustrial.embr.snmp.opc.types.toStatusCode
import java.time.Clock
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ScheduledExecutorService
import kotlin.jvm.optionals.getOrNull
import org.eclipse.milo.opcua.sdk.server.AddressSpace
import org.eclipse.milo.opcua.sdk.server.AddressSpaceComposite
import org.eclipse.milo.opcua.sdk.server.AddressSpaceFilter
import org.eclipse.milo.opcua.sdk.server.Lifecycle
import org.eclipse.milo.opcua.sdk.server.ManagedAddressSpaceFragmentWithLifecycle
import org.eclipse.milo.opcua.sdk.server.OpcUaServer
import org.eclipse.milo.opcua.sdk.server.SimpleAddressSpaceFilter
import org.eclipse.milo.opcua.sdk.server.items.DataItem
import org.eclipse.milo.opcua.sdk.server.items.MonitoredItem
import org.eclipse.milo.opcua.stack.core.AttributeId
import org.eclipse.milo.opcua.stack.core.StatusCodes
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.QualifiedName
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode
import org.eclipse.milo.opcua.stack.core.types.enumerated.TimestampsToReturn
import org.eclipse.milo.opcua.stack.core.types.structured.ReadValueId
import org.eclipse.milo.opcua.stack.core.types.structured.ViewDescription
import org.eclipse.milo.opcua.stack.core.types.structured.WriteValue

class OidAddressSpace(
    val device: SnmpAgentDevice,
    composite: AddressSpaceComposite,
    private val model: ObjectModel,
    private val events: SnmpAgentEventBus,
    private val executor: ScheduledExecutorService,
    private val clock: Clock,
    val deviceContext: DeviceContext = device.context.deviceContext,
) :
    ManagedAddressSpaceFragmentWithLifecycle(deviceContext.server, composite),
    Lifecycle,
    DeviceContext by deviceContext {

    private val filter = SimpleAddressSpaceFilter.create { OidNodePath.parse(it.getPath()) != null }
    private val attributes = OidNodeAttributes(device, deviceContext, model)
    private val references by lazy { OidNodeReferences(device, deviceContext) }
    private val pollingCreation = lazy {
        OidPolling(this, events, executor, clock, device.context.logger)
    }
    private val polling by pollingCreation

    init {
        lifecycleManager.addShutdownTask {
            if (pollingCreation.isInitialized()) polling.shutdown()
        }
    }

    override fun read(
        context: AddressSpace.ReadContext,
        maxAge: Double,
        timestamps: TimestampsToReturn,
        readValueIds: List<ReadValueId>,
    ): List<DataValue> = readValues(readValueIds, RequestUrgency.INTERACTIVE).join()

    fun readValues(
        readValueIds: List<ReadValueId>,
        urgency: RequestUrgency,
    ): CompletableFuture<List<DataValue>> {
        val requests = readValueIds.map { ReadRequest(it) }
        val (agentValueReads, attributeReads) = requests.partition { it.isAgentValueRead() }
        attributeReads.forEach {
            it.value = attributes.read(it.readValueId.nodeId, it.path, it.attributeId)
        }
        return device.client.read(agentValueReads.map { it.oid }, urgency).thenApply { results ->
            results.zip(agentValueReads).forEach { (result, request) ->
                request.value = result.value.toDataValue()
            }
            requests.map { it.value!! }
        }
    }

    override fun write(
        context: AddressSpace.WriteContext,
        writeValues: List<WriteValue>,
    ): List<StatusCode?> {
        val requests = writeValues.map { WriteRequest(it) }
        requests.forEach { it.value = it.rejection() }

        val valueWrites = requests.filter { it.value == null }
        device.client
            .write(valueWrites.map { it.oid to it.writeValue.value.value.value })
            .join()
            .zip(valueWrites)
            .forEach { (result, request) -> request.value = result.value.toStatusCode() }

        return requests.map { it.value }
    }

    override fun browse(
        context: AddressSpace.BrowseContext,
        view: ViewDescription,
        nodeIds: List<NodeId>,
    ): List<AddressSpace.ReferenceResult> {
        val paths = nodeIds.map { OidNodePath.parse(it.getPath())!! }
        if (!context.isClientBrowse()) {
            return nodeIds.zip(paths).map { (nodeId, path) ->
                AddressSpace.ReferenceResult.of(references.typeDefinition(nodeId, path))
            }
        }
        device.discovery.prepareToBrowse(paths.filter { !it.hasProperty }.map { it.oid })
        return nodeIds.zip(paths).map { (nodeId, path) ->
            AddressSpace.ReferenceResult.of(references.browse(nodeId, path))
        }
    }

    override fun onDataItemsCreated(items: List<DataItem>) {
        model.pin(items.subscribedOids())
        polling.add(items)
    }

    override fun onDataItemsModified(items: List<DataItem>) = polling.refresh()

    override fun onDataItemsDeleted(items: List<DataItem>) {
        model.unpin(items.subscribedOids())
        polling.remove(items)
    }

    override fun onMonitoringModeChanged(items: List<MonitoredItem>) = polling.refresh()

    override fun getFilter(): AddressSpaceFilter = filter

    private fun List<DataItem>.subscribedOids(): List<Oid> = map {
        it.readValueId.nodeId.getPath()
    }
        .mapNotNull { OidNodePath.parse(it) }
        .filter { !it.hasProperty }
        .map { it.oid }

    private fun NodeId.getPath(): String = device.stripDeviceName(this)

    private fun AddressSpace.BrowseContext.isClientBrowse(): Boolean = session.isPresent

    private inner class ReadRequest(val readValueId: ReadValueId) : OidValue<DataValue?> {
        val path = OidNodePath.parse(readValueId.nodeId.getPath())!!
        override val oid = path.oid
        override var value: DataValue? = null
        val attributeId: AttributeId? = AttributeId.from(readValueId.attributeId).getOrNull()

        fun isAgentValueRead(): Boolean =
            attributeId == AttributeId.Value && !path.hasProperty && !attributes.isFolder(oid)
    }

    private inner class WriteRequest(val writeValue: WriteValue) : OidValue<StatusCode?> {
        val path = OidNodePath.parse(writeValue.nodeId.getPath())!!
        override val oid = path.oid
        override var value: StatusCode? = null

        fun rejection(): StatusCode? =
            when {
                AttributeId.from(writeValue.attributeId).getOrNull() != AttributeId.Value ->
                    StatusCode(StatusCodes.Bad_NotImplemented)
                !writeValue.indexRange.isNullOrEmpty() -> StatusCode(StatusCodes.Bad_NotImplemented)
                path.hasProperty || attributes.isFolder(oid) ->
                    StatusCode(StatusCodes.Bad_NotWritable)
                else -> null
            }
    }

    override fun getDeviceNodeId(): NodeId = super.getDeviceNodeId()

    override fun getServer(): OpcUaServer = super.getServer()

    override fun nodeId(id: Any): NodeId = super.nodeId(id)

    override fun qualifiedName(name: String): QualifiedName = super.qualifiedName(name)
}
