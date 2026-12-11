package com.mussonindustrial.embr.snmp.agents.opc.browse

import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceContext
import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.agents.objects.ObjectModel
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.opc.types.nodeId
import org.eclipse.milo.opcua.sdk.core.AccessLevel
import org.eclipse.milo.opcua.sdk.core.ValueRank
import org.eclipse.milo.opcua.stack.core.AttributeId
import org.eclipse.milo.opcua.stack.core.OpcUaDataType
import org.eclipse.milo.opcua.stack.core.StatusCodes
import org.eclipse.milo.opcua.stack.core.UaException
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.QualifiedName
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned.ubyte
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned.uint
import org.eclipse.milo.opcua.stack.core.types.enumerated.NodeClass

class OidNodeAttributes(
    private val device: SnmpAgentDevice,
    private val deviceContext: DeviceContext,
    private val model: ObjectModel,
) {
    fun isFolder(oid: Oid): Boolean = device.discovery.tree.snapshot(oid)?.isFolder == true

    fun read(nodeId: NodeId, path: OidNodePath, attributeId: AttributeId?): DataValue =
        try {
            val property =
                path.property?.let {
                    OidProperty.from(it)
                        ?: throw UaException(StatusCode(StatusCodes.Bad_NodeIdUnknown))
                }
            val value =
                when (attributeId) {
                    AttributeId.NodeId -> nodeId
                    AttributeId.WriteMask,
                    AttributeId.UserWriteMask -> uint(0)
                    else ->
                        if (property != null) resolveProperty(property, path.oid, attributeId)
                        else resolveOid(path.oid, attributeId)
                }
            DataValue(Variant(value))
        } catch (e: UaException) {
            DataValue(e.statusCode)
        }

    private fun resolveOid(oid: Oid, attributeId: AttributeId?): Any? {
        val snapshot = device.discovery.tree.snapshot(oid)
        val isFolder = snapshot?.isFolder == true
        val displayName = snapshot?.displayName ?: oid.numeric
        return when (attributeId) {
            AttributeId.NodeClass -> if (isFolder) NodeClass.Object else NodeClass.Variable
            AttributeId.BrowseName -> deviceContext.qualifiedName(displayName)
            AttributeId.DisplayName -> LocalizedText.english(displayName)
            AttributeId.Description -> LocalizedText.english(oid.numeric)
            AttributeId.EventNotifier ->
                if (isFolder) ubyte(0) else throw invalidAttribute(attributeId)
            else ->
                if (isFolder) throw invalidAttribute(attributeId)
                else resolveVariable(attributeId, dataTypeOf(oid), AccessLevel.READ_WRITE)
        }
    }

    private fun resolveProperty(property: OidProperty, oid: Oid, attributeId: AttributeId?): Any? =
        when (attributeId) {
            AttributeId.NodeClass -> NodeClass.Variable
            AttributeId.BrowseName -> QualifiedName(0, property.nodeName)
            AttributeId.DisplayName -> LocalizedText.english(property.nodeName)
            AttributeId.Description -> LocalizedText.english("")
            AttributeId.Value -> property.valueOf(model.describe(oid))
            else -> resolveVariable(attributeId, property.dataType, AccessLevel.READ_ONLY)
        }

    private fun resolveVariable(
        attributeId: AttributeId?,
        dataType: NodeId,
        accessLevel: Set<AccessLevel>,
    ): Any? =
        when (attributeId) {
            AttributeId.DataType -> dataType
            AttributeId.ValueRank -> ValueRank.Scalar.value
            AttributeId.ArrayDimensions -> null
            AttributeId.AccessLevel,
            AttributeId.UserAccessLevel -> AccessLevel.toValue(accessLevel)
            AttributeId.Historizing -> false
            else -> throw invalidAttribute(attributeId)
        }

    private fun dataTypeOf(oid: Oid): NodeId =
        model.describe(oid)?.dataType?.nodeId ?: OpcUaDataType.String.nodeId

    private fun invalidAttribute(attributeId: AttributeId?) =
        UaException(StatusCodes.Bad_AttributeIdInvalid, "attributeId: $attributeId")
}
