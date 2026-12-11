package com.mussonindustrial.embr.snmp.opc

import org.eclipse.milo.opcua.sdk.core.Reference
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId

interface SnmpAgentStaticNodes {

    fun StaticAddressSpace.addNodes()

    fun StaticAddressSpace.extraReferences(nodeId: NodeId): List<Reference> = emptyList()
}
