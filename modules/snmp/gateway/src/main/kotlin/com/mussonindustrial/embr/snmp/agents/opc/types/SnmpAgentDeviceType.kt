package com.mussonindustrial.embr.snmp.agents.opc.types

import com.mussonindustrial.embr.snmp.agents.opc.browse.OidNaming
import com.mussonindustrial.embr.snmp.opc.SnmpNamespace
import com.mussonindustrial.embr.snmp.opc.SnmpNodeIds
import com.mussonindustrial.embr.snmp.opc.addComponentOf
import com.mussonindustrial.embr.snmp.opc.addModellingRule
import com.mussonindustrial.embr.snmp.opc.addNode
import com.mussonindustrial.embr.snmp.opc.addOrganizedBy
import com.mussonindustrial.embr.snmp.opc.addSubtypeOf
import org.eclipse.milo.opcua.sdk.server.nodes.UaFolderNode
import org.eclipse.milo.opcua.sdk.server.nodes.UaMethodNode
import org.eclipse.milo.opcua.sdk.server.nodes.UaNodeContext
import org.eclipse.milo.opcua.sdk.server.nodes.UaObjectTypeNode
import org.eclipse.milo.opcua.stack.core.NodeIds
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned
import org.eclipse.milo.opcua.stack.core.types.structured.AccessRestrictionType

object SnmpAgentDeviceType {

    const val BROWSE_NAME = "SnmpAgentDeviceType"

    private fun method(nodeId: NodeId, browseName: String, parent: NodeId) =
        UaMethodNode(
                SnmpNamespace.nodeContext,
                nodeId,
                SnmpNamespace.qualifiedName(browseName),
                LocalizedText.english(browseName),
                LocalizedText.english(""),
                Unsigned.uint(0),
                Unsigned.uint(0),
                true,
                true,
            )
            .apply {
                addNode(SnmpNamespace.nodeManager)
                addComponentOf(parent.expanded())
                addModellingRule(NodeIds.ModellingRule_Mandatory.expanded())

                accessRestrictions = AccessRestrictionType.of()
            }

    fun register(nodeContext: UaNodeContext) {
        val type =
            UaObjectTypeNode(
                    nodeContext,
                    SnmpNodeIds.SNMP_AGENT_DEVICE_TYPE,
                    SnmpNamespace.qualifiedName(BROWSE_NAME),
                    LocalizedText.english(BROWSE_NAME),
                    LocalizedText.english(""),
                    Unsigned.uint(0),
                    Unsigned.uint(0),
                    false,
                )
                .apply {
                    addNode(nodeContext.nodeManager)
                    addSubtypeOf(NodeIds.BaseObjectType.expanded())

                    accessRestrictions = AccessRestrictionType.of()
                }

        OidNaming.entries.forEach { naming ->
            UaFolderNode(
                    nodeContext,
                    SnmpNamespace.nodeId("${BROWSE_NAME}.${naming.folderName}"),
                    SnmpNamespace.qualifiedName(naming.folderName),
                    LocalizedText.english(""),
                )
                .apply {
                    addNode(nodeContext.nodeManager)
                    addOrganizedBy(type.nodeId.expanded())

                    accessRestrictions = AccessRestrictionType.of()
                }
        }

        method(SnmpNodeIds.SNMP_AGENT_DEVICE_TYPE_WALK, "Walk", type.nodeId)
        method(
            SnmpNodeIds.SNMP_AGENT_DEVICE_TYPE_READ_TABLE,
            "ReadTable",
            type.nodeId,
        )
    }
}
