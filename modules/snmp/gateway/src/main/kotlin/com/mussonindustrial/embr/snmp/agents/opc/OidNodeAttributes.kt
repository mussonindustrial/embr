package com.mussonindustrial.embr.snmp.agents.opc

import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceContext
import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.agents.opc.nodes.DescriptorSuffixNode
import com.mussonindustrial.embr.snmp.model.ExtendedOid
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.toSnmp4j
import org.eclipse.milo.opcua.sdk.core.AccessLevel
import org.eclipse.milo.opcua.sdk.core.ValueRank
import org.eclipse.milo.opcua.stack.core.AttributeId
import org.eclipse.milo.opcua.stack.core.OpcUaDataType
import org.eclipse.milo.opcua.stack.core.StatusCodes
import org.eclipse.milo.opcua.stack.core.UaException
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned.ubyte
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned.uint
import org.eclipse.milo.opcua.stack.core.types.enumerated.NodeClass

class OidNodeAttributes(
    private val device: SnmpAgentDevice,
    private val deviceContext: DeviceContext,
) {
    fun isFolder(oid: Oid): Boolean =
        device.discovery.tree.snapshot(oid.toSnmp4j())?.isFolder == true

    fun read(nodeId: NodeId, oid: ExtendedOid, attributeId: AttributeId?): DataValue =
        try {
            val value =
                if (oid.hasSuffix) resolveSuffix(nodeId, oid, attributeId)
                else resolve(nodeId, oid, attributeId)
            DataValue(Variant(value))
        } catch (e: UaException) {
            DataValue(e.statusCode)
        }

    private fun resolve(nodeId: NodeId, oid: Oid, attributeId: AttributeId?): Any? {
        val snapshot = device.discovery.tree.snapshot(oid.toSnmp4j())
        val isFolder = snapshot?.isFolder == true
        val displayName = snapshot?.displayName ?: oid.numeric
        return when (attributeId) {
            AttributeId.NodeId -> nodeId
            AttributeId.NodeClass -> if (isFolder) NodeClass.Object else NodeClass.Variable
            AttributeId.BrowseName -> deviceContext.qualifiedName(displayName)
            AttributeId.DisplayName -> LocalizedText.english(displayName)
            AttributeId.Description -> LocalizedText.english(oid.numeric)
            AttributeId.WriteMask,
            AttributeId.UserWriteMask -> uint(0)
            else -> if (isFolder) resolveFolder(attributeId) else resolveVariable(oid, attributeId)
        }
    }

    private fun resolveFolder(attributeId: AttributeId?): Any? =
        when (attributeId) {
            AttributeId.EventNotifier -> ubyte(0)
            else -> throw invalidAttribute(attributeId)
        }

    private fun resolveVariable(oid: Oid, attributeId: AttributeId?): Any? =
        when (attributeId) {
            AttributeId.DataType ->
                device.model.describe(oid)?.dataType?.nodeId ?: OpcUaDataType.String.nodeId
            AttributeId.ValueRank -> ValueRank.Scalar.value
            AttributeId.ArrayDimensions -> null
            AttributeId.AccessLevel,
            AttributeId.UserAccessLevel -> AccessLevel.toValue(AccessLevel.READ_WRITE)
            AttributeId.Historizing -> false
            else -> throw invalidAttribute(attributeId)
        }

    private fun resolveSuffix(nodeId: NodeId, oid: ExtendedOid, attributeId: AttributeId?): Any? {
        val suffix = oid.suffix!!
        DescriptorSuffixNode.from(suffix)?.let {
            val context = DescriptorSuffixNode.Context(nodeId, device, device.model.describe(oid))
            return it.readAttribute(context, attributeId)
        }
        throw UaException(StatusCode(StatusCodes.Bad_NodeIdUnknown))
    }

    private fun invalidAttribute(attributeId: AttributeId?) =
        UaException(StatusCodes.Bad_AttributeIdInvalid, "attributeId: $attributeId")
}
