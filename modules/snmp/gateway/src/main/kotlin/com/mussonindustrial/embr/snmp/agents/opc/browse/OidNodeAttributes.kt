package com.mussonindustrial.embr.snmp.agents.opc.browse

import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceContext
import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.model.Oid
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
    fun isFolder(oid: Oid): Boolean = device.discovery.tree.snapshot(oid)?.isFolder == true

    fun read(nodeId: NodeId, path: OidNodePath, attributeId: AttributeId?): DataValue =
        try {
            val value =
                if (path.hasProperty) resolveProperty(nodeId, path, attributeId)
                else resolve(nodeId, path.oid, attributeId)
            DataValue(Variant(value))
        } catch (e: UaException) {
            DataValue(e.statusCode)
        }

    private fun resolve(nodeId: NodeId, oid: Oid, attributeId: AttributeId?): Any? {
        val snapshot = device.discovery.tree.snapshot(oid)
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
                device.client.model.describe(oid)?.dataType?.nodeId ?: OpcUaDataType.String.nodeId
            AttributeId.ValueRank -> ValueRank.Scalar.value
            AttributeId.ArrayDimensions -> null
            AttributeId.AccessLevel,
            AttributeId.UserAccessLevel -> AccessLevel.toValue(AccessLevel.READ_WRITE)
            AttributeId.Historizing -> false
            else -> throw invalidAttribute(attributeId)
        }

    private fun resolveProperty(
        nodeId: NodeId,
        path: OidNodePath,
        attributeId: AttributeId?,
    ): Any? {
        OidPropertyNode.from(path.property!!)?.let {
            val context =
                OidPropertyNode.Context(nodeId, device, device.client.model.describe(path.oid))
            return it.readAttribute(context, attributeId)
        }
        throw UaException(StatusCode(StatusCodes.Bad_NodeIdUnknown))
    }

    private fun invalidAttribute(attributeId: AttributeId?) =
        UaException(StatusCodes.Bad_AttributeIdInvalid, "attributeId: $attributeId")
}
