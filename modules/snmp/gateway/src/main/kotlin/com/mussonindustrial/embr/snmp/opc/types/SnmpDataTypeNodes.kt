package com.mussonindustrial.embr.snmp.opc.types

import com.mussonindustrial.embr.snmp.agents.values.SnmpDataType
import com.mussonindustrial.embr.snmp.opc.SnmpNamespace
import com.mussonindustrial.embr.snmp.opc.addNode
import com.mussonindustrial.embr.snmp.opc.addSubtypeOf
import org.eclipse.milo.opcua.sdk.server.nodes.UaDataTypeNode
import org.eclipse.milo.opcua.sdk.server.nodes.UaNodeContext
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned.uint
import org.eclipse.milo.opcua.stack.core.types.structured.AccessRestrictionType

object SnmpDataTypeNodes {

    fun registerAll(nodeContext: UaNodeContext) {
        SnmpDataType.entries.forEach { register(nodeContext, it) }
    }

    private fun register(nodeContext: UaNodeContext, dataType: SnmpDataType) {
        UaDataTypeNode(
                nodeContext,
                dataType.nodeId,
                SnmpNamespace.qualifiedName(dataType.displayName),
                LocalizedText.english(dataType.displayName),
                LocalizedText.english(""),
                uint(0),
                uint(0),
                false,
            )
            .apply {
                addNode(nodeContext.nodeManager)
                addSubtypeOf(dataType.parentType.expanded())

                accessRestrictions = AccessRestrictionType.of()
            }
    }
}
