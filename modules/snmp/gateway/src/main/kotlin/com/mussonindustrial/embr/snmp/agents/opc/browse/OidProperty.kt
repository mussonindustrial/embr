package com.mussonindustrial.embr.snmp.agents.opc.browse

import com.mussonindustrial.embr.snmp.agents.objects.ObjectModel
import org.eclipse.milo.opcua.stack.core.OpcUaDataType
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId

enum class OidProperty(
    val nodeName: String,
    val dataType: NodeId,
    val valueOf: (ObjectModel.Descriptor?) -> Any?,
) {
    DATA_TYPE("DataType", OpcUaDataType.String.nodeId, { it?.dataType?.displayName });

    companion object {
        fun from(nodeName: String): OidProperty? = entries.firstOrNull { it.nodeName == nodeName }
    }
}
