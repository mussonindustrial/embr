package com.mussonindustrial.embr.snmp.agents.opc

import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.agents.opc.methods.ReadTableMethodNode
import com.mussonindustrial.embr.snmp.agents.opc.methods.WalkMethodNode
import com.mussonindustrial.embr.snmp.opc.SnmpNamespace
import com.mussonindustrial.embr.snmp.opc.StaticAddressSpace
import com.mussonindustrial.embr.snmp.opc.addComponentOf
import com.mussonindustrial.embr.snmp.opc.addHasTypeDefinition
import com.mussonindustrial.embr.snmp.opc.addNode
import com.mussonindustrial.embr.snmp.opc.addOrganizedBy
import org.eclipse.milo.opcua.sdk.server.AddressSpaceComposite
import org.eclipse.milo.opcua.sdk.server.nodes.UaMethodNode
import org.eclipse.milo.opcua.sdk.server.nodes.UaObjectNode
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UInteger

class DeviceAddressSpace(private val device: SnmpAgentDevice, composite: AddressSpaceComposite) :
    StaticAddressSpace(device.context.deviceContext, composite) {

    override fun addNodes() {
        addDeviceNode()
        addMethod(ReadTableMethodNode(nodeContext, nodeId("ReadTable"), device))
        addMethod(WalkMethodNode(nodeContext, nodeId("Walk"), device))
    }

    private fun addDeviceNode() {
        UaObjectNode(
                nodeContext,
                deviceNodeId,
                qualifiedName("[${name}]"),
                LocalizedText("[${name}]"),
                LocalizedText("SNMP Agent Device"),
                UInteger.MIN,
                UInteger.MIN,
            )
            .apply {
                addNode(nodeManager)
                addHasTypeDefinition(SnmpNamespace.NodesIds.SnmpAgentDeviceType.expanded())
                addOrganizedBy(rootNodeId.expanded())
            }
    }

    private fun addMethod(method: UaMethodNode) {
        method.addNode(nodeManager)
        method.addComponentOf(deviceNodeId.expanded())
    }
}
