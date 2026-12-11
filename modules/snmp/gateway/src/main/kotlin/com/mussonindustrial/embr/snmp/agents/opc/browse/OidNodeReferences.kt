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
    private val attributes: OidNodeAttributes,
) {
    private val tree = device.discovery.tree

    fun browse(nodeId: NodeId, path: OidNodePath): List<Reference> =
        if (path.hasProperty) propertyReferences(nodeId, path) else oidReferences(nodeId, path)

    fun typeDefinition(nodeId: NodeId, path: OidNodePath): List<Reference> =
        listOf(nodeId.hasTypeDefinition(typeDefinitionOf(path).expanded()))

    private fun typeDefinitionOf(path: OidNodePath): NodeId =
        when {
            path.hasProperty -> NodeIds.PropertyType
            tree.snapshot(path.oid)?.isFolder == true -> NodeIds.FolderType
            else -> NodeIds.BaseDataVariableType
        }

    private fun oidNodeId(oid: Oid, naming: OidNaming): NodeId =
        if (oid.isRoot) deviceContext.nodeId(naming.folderName)
        else deviceContext.nodeId(naming.nameOf(oid, device.mibs))

    private fun oidReferences(nodeId: NodeId, path: OidNodePath): List<Reference> {
        val oid = path.oid
        val children = tree.presentedChildren(oid)
        val snapshot = tree.snapshot(oid)
        val parent = snapshot?.presentedParent ?: Oid.ROOT

        return buildList {
            add(nodeId.organizedBy(oidNodeId(parent, path.naming).expanded()))
            if (snapshot?.isFolder == true) {
                add(nodeId.hasTypeDefinition(NodeIds.FolderType.expanded()))
                children.forEach {
                    add(nodeId.organizes(oidNodeId(it.oid, path.naming).expanded()))
                }
            } else {
                add(nodeId.hasTypeDefinition(NodeIds.BaseDataVariableType.expanded()))
                attributes.propertiesOf(oid).forEach {
                    add(nodeId.hasProperty(propertyNodeId(path, it).expanded()))
                }
            }
        }
    }

    private fun propertyReferences(nodeId: NodeId, path: OidNodePath): List<Reference> =
        listOf(
            nodeId.hasTypeDefinition(NodeIds.PropertyType.expanded()),
            nodeId.propertyOf(oidNodeId(path.oid, path.naming).expanded()),
        )

    private fun propertyNodeId(path: OidNodePath, property: OidProperty): NodeId =
        deviceContext.nodeId(path.copy(property = property.nodeName).toIdentifier(device.mibs))
}
