package com.mussonindustrial.embr.snmp.agents.opc.browse

import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.model.asExtendedOid
import com.mussonindustrial.embr.snmp.model.isOid
import com.mussonindustrial.embr.snmp.model.toSnmp4j
import com.mussonindustrial.embr.snmp.opc.DeviceContextManagedAddressSpaceFragment
import kotlin.jvm.optionals.getOrNull
import org.eclipse.milo.opcua.sdk.server.AddressSpace
import org.eclipse.milo.opcua.sdk.server.AddressSpaceComposite
import org.eclipse.milo.opcua.sdk.server.AddressSpaceFilter
import org.eclipse.milo.opcua.sdk.server.SimpleAddressSpaceFilter
import org.eclipse.milo.opcua.sdk.server.items.DataItem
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

    private val filter = SimpleAddressSpaceFilter.create { it.getPath().isOid() }
    private val attributes = OidNodeAttributes(device, deviceContext)
    private val references by lazy { OidNodeReferences(device, deviceContext) }

    override fun read(
        context: AddressSpace.ReadContext,
        maxAge: Double,
        timestamps: TimestampsToReturn,
        readValueIds: List<ReadValueId>,
    ): List<DataValue> {
        val requests = readValueIds.map { ReadRequest(it) }

        val agentValueReads = requests.filter { it.isAgentValueRead() }
        device.client.read(agentValueReads.map { it.oid }).join().zip(agentValueReads).forEach {
            (result, request) ->
            request.value = result.value
        }

        requests
            .filter { it.value == null }
            .forEach { it.value = attributes.read(it.readValueId.nodeId, it.oid, it.attributeId) }

        return requests.map { it.value!! }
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
        val oids = nodeIds.map { it.getPath().asExtendedOid() }
        if (!context.isClientBrowse()) {
            return nodeIds.zip(oids).map { (nodeId, oid) ->
                AddressSpace.ReferenceResult.of(references.typeDefinition(nodeId, oid))
            }
        }
        device.discovery.prepareToBrowse(oids.filter { !it.hasSuffix }.map { it.toSnmp4j() })
        return nodeIds.zip(oids).map { (nodeId, oid) ->
            AddressSpace.ReferenceResult.of(references.browse(nodeId, oid))
        }
    }

    override fun onDataItemsCreated(items: List<DataItem>) {
        device.client.model.pin(items.subscribedOids())
        super.onDataItemsCreated(items)
    }

    override fun onDataItemsDeleted(items: List<DataItem>) {
        device.client.model.unpin(items.subscribedOids())
        super.onDataItemsDeleted(items)
    }

    override fun getFilter(): AddressSpaceFilter = filter

    private fun List<DataItem>.subscribedOids(): List<Oid> = map {
        it.readValueId.nodeId.getPath()
    }
        .filter { it.isOid() }
        .map { it.asExtendedOid() }
        .filter { !it.hasSuffix }

    private fun NodeId.getPath(): String = device.stripDeviceName(this)

    private fun AddressSpace.BrowseContext.isClientBrowse(): Boolean = session.isPresent

    private inner class ReadRequest(val readValueId: ReadValueId) : OidValue<DataValue?> {
        override val oid = readValueId.nodeId.getPath().asExtendedOid()
        override var value: DataValue? = null
        val attributeId: AttributeId? = AttributeId.from(readValueId.attributeId).getOrNull()

        fun isAgentValueRead(): Boolean =
            attributeId == AttributeId.Value && !oid.hasSuffix && !attributes.isFolder(oid)
    }

    private inner class WriteRequest(val writeValue: WriteValue) : OidValue<StatusCode?> {
        override val oid = writeValue.nodeId.getPath().asExtendedOid()
        override var value: StatusCode? = null

        fun rejection(): StatusCode? =
            when {
                AttributeId.from(writeValue.attributeId).getOrNull() != AttributeId.Value ->
                    StatusCode(StatusCodes.Bad_NotImplemented)
                !writeValue.indexRange.isNullOrEmpty() -> StatusCode(StatusCodes.Bad_NotImplemented)
                oid.hasSuffix || attributes.isFolder(oid) -> StatusCode(StatusCodes.Bad_NotWritable)
                else -> null
            }
    }
}
