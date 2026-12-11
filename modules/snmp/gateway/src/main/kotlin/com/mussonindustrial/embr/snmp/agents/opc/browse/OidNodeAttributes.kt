package com.mussonindustrial.embr.snmp.agents.opc.browse

import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceContext
import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.agents.discovery.OidTree
import com.mussonindustrial.embr.snmp.model.Oid
import org.eclipse.milo.opcua.sdk.core.AccessLevel
import org.eclipse.milo.opcua.sdk.core.ValueRank
import org.eclipse.milo.opcua.stack.core.AttributeId
import org.eclipse.milo.opcua.stack.core.NodeIds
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
) {
    fun isFolder(oid: Oid): Boolean = device.discovery.tree.snapshot(oid)?.isFolder == true

    fun propertiesOf(oid: Oid): List<OidProperty> {
        val source = propertySource(oid)
        return OidProperty.entries.filter { it.appliesTo(source) }
    }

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
                        else resolveOid(path.oid, path.naming, attributeId)
                }
            DataValue(Variant(value))
        } catch (e: UaException) {
            DataValue(e.statusCode)
        }

    fun readUnresolved(nodeId: NodeId, path: String, attributeId: AttributeId?): DataValue =
        try {
            val value =
                when (attributeId) {
                    AttributeId.NodeId -> nodeId
                    AttributeId.NodeClass -> NodeClass.Variable
                    AttributeId.BrowseName -> deviceContext.qualifiedName(path)
                    AttributeId.DisplayName -> LocalizedText.english(path)
                    AttributeId.Description ->
                        LocalizedText.english(OidNodePath.unresolvedReason(path, device.mibs))
                    AttributeId.WriteMask,
                    AttributeId.UserWriteMask -> uint(0)
                    AttributeId.Value -> throw UaException(StatusCodes.Bad_NodeIdUnknown, path)
                    else ->
                        resolveVariable(
                            attributeId,
                            NodeIds.BaseDataType,
                            ValueRank.Scalar.value,
                            AccessLevel.READ_WRITE,
                        )
                }
            DataValue(Variant(value))
        } catch (e: UaException) {
            DataValue(e.statusCode)
        }

    private fun resolveOid(oid: Oid, naming: OidNaming, attributeId: AttributeId?): Any? {
        val snapshot = device.discovery.tree.snapshot(oid)
        val isFolder = snapshot?.isFolder == true
        val displayName = displayNameOf(oid, naming, snapshot)
        return when (attributeId) {
            AttributeId.NodeClass -> if (isFolder) NodeClass.Object else NodeClass.Variable
            AttributeId.BrowseName -> deviceContext.qualifiedName(displayName)
            AttributeId.DisplayName -> LocalizedText.english(displayName)
            AttributeId.Description -> LocalizedText.english(descriptionOf(oid, naming))
            AttributeId.EventNotifier ->
                if (isFolder) ubyte(0) else throw invalidAttribute(attributeId)
            else ->
                if (isFolder) throw invalidAttribute(attributeId)
                else
                    resolveVariable(
                        attributeId,
                        dataTypeOf(oid),
                        ValueRank.Scalar.value,
                        AccessLevel.READ_WRITE,
                    )
        }
    }

    private fun resolveProperty(property: OidProperty, oid: Oid, attributeId: AttributeId?): Any? =
        when (attributeId) {
            AttributeId.NodeClass -> NodeClass.Variable
            AttributeId.BrowseName -> QualifiedName(0, property.nodeName)
            AttributeId.DisplayName -> LocalizedText.english(property.nodeName)
            AttributeId.Description -> LocalizedText.english("")
            AttributeId.Value -> property.valueOf(propertySource(oid))
            else ->
                resolveVariable(
                    attributeId,
                    property.dataType,
                    property.valueRank,
                    AccessLevel.READ_ONLY,
                )
        }

    private fun resolveVariable(
        attributeId: AttributeId?,
        dataType: NodeId,
        valueRank: Int,
        accessLevel: Set<AccessLevel>,
    ): Any? =
        when (attributeId) {
            AttributeId.DataType -> dataType
            AttributeId.ValueRank -> valueRank
            AttributeId.ArrayDimensions ->
                if (valueRank == ValueRank.OneDimension.value) arrayOf(uint(0)) else null
            AttributeId.AccessLevel,
            AttributeId.UserAccessLevel -> AccessLevel.toValue(accessLevel)
            AttributeId.Historizing -> false
            else -> throw invalidAttribute(attributeId)
        }

    private fun displayNameOf(oid: Oid, naming: OidNaming, snapshot: OidTree.Snapshot?): String {
        val numeric = snapshot?.displayName ?: oid.numeric
        if (naming == OidNaming.NUMERIC) return numeric
        val match = device.mibs.nearest(oid) ?: return numeric
        val parent = snapshot?.presentedParent ?: Oid.ROOT
        if (match.mibObject.oid.size <= parent.size) return numeric
        return match.displayName
    }

    private fun descriptionOf(oid: Oid, naming: OidNaming): String {
        val otherName =
            when (naming) {
                OidNaming.NUMERIC -> device.mibs.symbolicName(oid) ?: oid.numeric
                OidNaming.SYMBOLIC -> oid.numeric
            }
        val description = device.mibs.describedBy(oid)?.description ?: return otherName
        return "$otherName\n\n$description"
    }

    private fun propertySource(oid: Oid) =
        OidProperty.Source(
            device.client.model.describe(oid),
            device.mibs.definitionOf(oid),
            deviceContext.server.staticEncodingContext,
        )

    private fun dataTypeOf(oid: Oid): NodeId =
        device.client.model.describe(oid)?.dataType?.nodeId
            ?: mibDataTypeOf(oid)?.nodeId
            ?: OpcUaDataType.String.nodeId

    private fun mibDataTypeOf(oid: Oid) = device.mibs.definitionOf(oid)?.dataType

    private fun invalidAttribute(attributeId: AttributeId?) =
        UaException(StatusCodes.Bad_AttributeIdInvalid, "attributeId: $attributeId")
}
