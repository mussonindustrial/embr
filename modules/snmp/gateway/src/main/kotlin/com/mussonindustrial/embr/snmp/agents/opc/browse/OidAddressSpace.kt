package com.mussonindustrial.embr.snmp.agents.opc.browse

import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestUrgency
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.opc.DeviceContextManagedAddressSpaceFragment
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import kotlin.jvm.optionals.getOrNull
import org.eclipse.milo.opcua.sdk.server.AddressSpace
import org.eclipse.milo.opcua.sdk.server.AddressSpaceComposite
import org.eclipse.milo.opcua.sdk.server.AddressSpaceFilter
import org.eclipse.milo.opcua.sdk.server.SimpleAddressSpaceFilter
import org.eclipse.milo.opcua.sdk.server.items.DataItem
import org.eclipse.milo.opcua.sdk.server.items.MonitoredItem
import org.eclipse.milo.opcua.stack.core.AttributeId
import org.eclipse.milo.opcua.stack.core.StatusCodes
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode
import org.eclipse.milo.opcua.stack.core.types.enumerated.TimestampsToReturn
import org.eclipse.milo.opcua.stack.core.types.structured.ReadValueId
import org.eclipse.milo.opcua.stack.core.types.structured.ViewDescription
import org.eclipse.milo.opcua.stack.core.types.structured.WriteValue

class OidAddressSpace(val device: SnmpAgentDevice, composite: AddressSpaceComposite) :
    DeviceContextManagedAddressSpaceFragment(device.context.deviceContext, composite) {

    private val filter = SimpleAddressSpaceFilter.create { OidNodePath.isOidPath(it.getPath()) }
    private val logger = device.client.logger.createSubLogger(OidAddressSpace::class.java)
    private val reportedPaths = ConcurrentHashMap.newKeySet<String>()
    private val attributes = OidNodeAttributes(device, deviceContext)
    private val references by lazy { OidNodeReferences(device, deviceContext, attributes) }
    private val pollingCreation = lazy { OidPolling(this, device.client) }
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
        attributeReads.forEach { request ->
            val nodeId = request.readValueId.nodeId
            request.value =
                request.path?.let { attributes.read(nodeId, it, request.attributeId) }
                    ?: attributes.readUnresolved(nodeId, nodeId.getPath(), request.attributeId)
        }
        return device.client.read(agentValueReads.map { it.oid }, urgency).thenApply { results ->
            results.zip(agentValueReads).forEach { (result, request) ->
                request.value = result.value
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
            .forEach { (result, request) -> request.value = result.value }

        return requests.map { it.value }
    }

    override fun browse(
        context: AddressSpace.BrowseContext,
        view: ViewDescription,
        nodeIds: List<NodeId>,
    ): List<AddressSpace.ReferenceResult> {
        val paths = nodeIds.map { resolve(it.getPath()) }
        if (!context.isClientBrowse()) {
            return nodeIds.zip(paths).map { (nodeId, path) ->
                AddressSpace.ReferenceResult.of(
                    path?.let { references.typeDefinition(nodeId, it) }.orEmpty(),
                )
            }
        }
        device.discovery.prepareToBrowse(
            paths.filterNotNull().filter { !it.hasProperty }.map { it.oid },
        )
        return nodeIds.zip(paths).map { (nodeId, path) ->
            AddressSpace.ReferenceResult.of(path?.let { references.browse(nodeId, it) }.orEmpty())
        }
    }

    override fun onDataItemsCreated(items: List<DataItem>) {
        device.client.model.pin(items.subscribedOids())
        polling.add(items)
    }

    override fun onDataItemsModified(items: List<DataItem>) = polling.refresh()

    override fun onDataItemsDeleted(items: List<DataItem>) {
        device.client.model.unpin(items.subscribedOids())
        polling.remove(items)
    }

    override fun onMonitoringModeChanged(items: List<MonitoredItem>) = polling.refresh()

    override fun getFilter(): AddressSpaceFilter = filter

    private fun List<DataItem>.subscribedOids(): List<Oid> = map {
        it.readValueId.nodeId.getPath()
    }
        .mapNotNull { resolve(it) }
        .filter { !it.hasProperty }
        .map { it.oid }

    private fun NodeId.getPath(): String = device.stripDeviceName(this)

    private fun resolve(path: String): OidNodePath? {
        val resolved = OidNodePath.parse(path, device.mibs)
        if (resolved == null && reportedPaths.add(path)) {
            logger.info(
                "'$path' does not name an OID: ${OidNodePath.unresolvedReason(path, device.mibs)}",
            )
        }
        if (resolved != null) reportedPaths.remove(path)
        return resolved
    }

    private fun unknownNode(): StatusCode = StatusCode(StatusCodes.Bad_NodeIdUnknown)

    private fun AddressSpace.BrowseContext.isClientBrowse(): Boolean = session.isPresent

    private inner class ReadRequest(val readValueId: ReadValueId) : OidValue<DataValue?> {
        val path = resolve(readValueId.nodeId.getPath())
        override val oid = path?.oid ?: Oid.ROOT
        override var value: DataValue? = null
        val attributeId: AttributeId? = AttributeId.from(readValueId.attributeId).getOrNull()

        fun isAgentValueRead(): Boolean =
            path != null &&
                attributeId == AttributeId.Value &&
                !path.hasProperty &&
                !attributes.isFolder(oid)
    }

    private inner class WriteRequest(val writeValue: WriteValue) : OidValue<StatusCode?> {
        val path = resolve(writeValue.nodeId.getPath())
        override val oid = path?.oid ?: Oid.ROOT
        override var value: StatusCode? = null

        fun rejection(): StatusCode? =
            when {
                path == null -> unknownNode()
                AttributeId.from(writeValue.attributeId).getOrNull() != AttributeId.Value ->
                    StatusCode(StatusCodes.Bad_NotImplemented)
                !writeValue.indexRange.isNullOrEmpty() -> StatusCode(StatusCodes.Bad_NotImplemented)
                path.hasProperty || attributes.isFolder(oid) ->
                    StatusCode(StatusCodes.Bad_NotWritable)
                else -> null
            }
    }
}
