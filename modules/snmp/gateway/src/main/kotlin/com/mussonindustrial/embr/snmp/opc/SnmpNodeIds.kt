package com.mussonindustrial.embr.snmp.opc

import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId

object SnmpNodeIds {
    val SNMP_AGENT_DEVICE_TYPE: NodeId
        get() = SnmpNamespace.nodeId(1000)

    val SNMP_AGENT_DEVICE_TYPE_READ_TABLE: NodeId
        get() = SnmpNamespace.nodeId(1010)

    val SNMP_AGENT_DEVICE_TYPE_WALK: NodeId
        get() = SnmpNamespace.nodeId(1020)

    val OID_VALUE: NodeId
        get() = SnmpNamespace.nodeId(2000)

    val OID_VALUE_ENCODING_DEFAULT_BINARY: NodeId
        get() = SnmpNamespace.nodeId(2001)
}
