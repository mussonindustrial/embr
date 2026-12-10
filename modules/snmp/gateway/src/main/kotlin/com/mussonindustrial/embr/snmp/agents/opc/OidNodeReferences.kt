package com.mussonindustrial.embr.snmp.agents.opc

import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceContext
import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.agents.opc.nodes.DescriptorSuffixNode
import com.mussonindustrial.embr.snmp.model.ExtendedOid
import com.mussonindustrial.embr.snmp.model.toSnmp4j
import com.mussonindustrial.embr.snmp.opc.hasProperty
import com.mussonindustrial.embr.snmp.opc.hasTypeDefinition
import com.mussonindustrial.embr.snmp.opc.organizedBy
import com.mussonindustrial.embr.snmp.opc.organizes
import com.mussonindustrial.embr.snmp.opc.propertyOf
import org.eclipse.milo.opcua.sdk.core.Reference
import org.eclipse.milo.opcua.stack.core.NodeIds
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.snmp4j.smi.OID

class OidNodeReferences(
    private val device: SnmpAgentDevice,
    private val deviceContext: DeviceContext,
) {
    private val tree = device.discovery.tree

    fun browse(nodeId: NodeId, oid: ExtendedOid): List<Reference> =
        if (oid.hasSuffix) suffixReferences(nodeId, oid) else oidReferences(nodeId, oid.toSnmp4j())

    fun typeDefinition(nodeId: NodeId, oid: ExtendedOid): List<Reference> =
        listOf(nodeId.hasTypeDefinition(typeDefinitionOf(oid).expanded()))

    private fun typeDefinitionOf(oid: ExtendedOid): NodeId =
        when {
            oid.hasSuffix -> NodeIds.PropertyType
            tree.snapshot(oid.toSnmp4j())?.isFolder == true -> NodeIds.FolderType
            else -> NodeIds.BaseDataVariableType
        }

    private fun oidNodeId(oid: OID): NodeId =
        if (oid.size() == 0) treeRootNodeId() else deviceContext.nodeId(oid.toDottedString())

    private fun treeRootNodeId(): NodeId = deviceContext.nodeId(OidTreeRootAddressSpace.ROOT)

    private fun oidReferences(nodeId: NodeId, oid: OID): List<Reference> {
        val children = tree.presentedChildren(oid)
        val snapshot = tree.snapshot(oid)
        val parent = snapshot?.presentedParent ?: OID()

        return buildList {
            add(nodeId.organizedBy(oidNodeId(parent).expanded()))
            if (snapshot?.isFolder == true) {
                add(nodeId.hasTypeDefinition(NodeIds.FolderType.expanded()))
                children.forEach { add(nodeId.organizes(oidNodeId(it.oid).expanded())) }
            } else {
                add(nodeId.hasTypeDefinition(NodeIds.BaseDataVariableType.expanded()))
                add(nodeId.hasProperty(dataTypeNodeId(oid).expanded()))
            }
        }
    }

    private fun suffixReferences(nodeId: NodeId, oid: ExtendedOid): List<Reference> =
        listOf(
            nodeId.hasTypeDefinition(NodeIds.PropertyType.expanded()),
            nodeId.propertyOf(oidNodeId(oid.toSnmp4j()).expanded()),
        )

    private fun dataTypeNodeId(oid: OID): NodeId =
        deviceContext.nodeId("${oid.toDottedString()}/${DescriptorSuffixNode.DataType.name}")
}
