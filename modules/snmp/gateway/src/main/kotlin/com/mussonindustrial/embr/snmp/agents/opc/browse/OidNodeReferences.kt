package com.mussonindustrial.embr.snmp.agents.opc.browse

import com.inductiveautomation.ignition.gateway.opcua.server.api.DeviceContext
import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.opc.hasProperty
import com.mussonindustrial.embr.snmp.opc.hasTypeDefinition
import com.mussonindustrial.embr.snmp.opc.organizedBy
import com.mussonindustrial.embr.snmp.opc.organizes
import com.mussonindustrial.embr.snmp.opc.propertyOf
import org.eclipse.milo.opcua.sdk.core.Reference
import org.eclipse.milo.opcua.stack.core.NodeIds
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId

class OidNodeReferences(
    private val device: SnmpAgentDevice,
    private val deviceContext: DeviceContext,
) {
    private val tree = device.discovery.tree

    fun browse(nodeId: NodeId, path: OidNodePath): List<Reference> =
        if (path.hasProperty) propertyReferences(nodeId, path.oid)
        else oidReferences(nodeId, path.oid)

    fun typeDefinition(nodeId: NodeId, path: OidNodePath): List<Reference> =
        listOf(nodeId.hasTypeDefinition(typeDefinitionOf(path).expanded()))

    private fun typeDefinitionOf(path: OidNodePath): NodeId =
        when {
            path.hasProperty -> NodeIds.PropertyType
            tree.snapshot(path.oid)?.isFolder == true -> NodeIds.FolderType
            else -> NodeIds.BaseDataVariableType
        }

    private fun oidNodeId(oid: Oid): NodeId =
        if (oid.isRoot) treeRootNodeId() else deviceContext.nodeId(oid.numeric)

    private fun treeRootNodeId(): NodeId = deviceContext.nodeId(SnmpAgentNumericRootNodes.ROOT)

    private fun oidReferences(nodeId: NodeId, oid: Oid): List<Reference> {
        val children = tree.presentedChildren(oid)
        val snapshot = tree.snapshot(oid)
        val parent = snapshot?.presentedParent ?: Oid.ROOT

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

    private fun propertyReferences(nodeId: NodeId, oid: Oid): List<Reference> =
        listOf(
            nodeId.hasTypeDefinition(NodeIds.PropertyType.expanded()),
            nodeId.propertyOf(oidNodeId(oid).expanded()),
        )

    private fun dataTypeNodeId(oid: Oid): NodeId =
        deviceContext.nodeId(OidNodePath(oid, OidProperty.DATA_TYPE.nodeName).toIdentifier())
}
