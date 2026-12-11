package com.mussonindustrial.embr.snmp.agents.devices

import com.inductiveautomation.ignition.gateway.opcua.server.api.Device
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentContext
import com.mussonindustrial.embr.snmp.agents.discovery.OidDiscovery
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentConnection
import com.mussonindustrial.embr.snmp.mibs.MibIndex
import org.eclipse.milo.opcua.sdk.server.AddressSpaceFragment
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId

interface SnmpAgentDevice : AddressSpaceFragment, Device {

    val context: SnmpAgentContext<*>
    val status: Status
    val client: SnmpAgentClient
    val discovery: OidDiscovery
    val mibs: MibIndex

    fun stripDeviceName(nodeId: NodeId): String {
        val id = nodeId.identifier.toString()
        val name = "[${context.deviceContext.name}]"
        return id.substring(id.indexOf(name) + name.length)
    }

    enum class Status(private val value: String, val connectionState: SnmpAgentConnection.State?) {
        CONNECTING("Connecting", SnmpAgentConnection.State.CONNECTING),
        CONNECTED("Connected", SnmpAgentConnection.State.CONNECTED),
        RECONNECT_WAIT("ReconnectWait", SnmpAgentConnection.State.RECONNECT_WAIT),
        RECONNECTING("Reconnecting", SnmpAgentConnection.State.RECONNECTING),
        FAULTED("Faulted", null);

        val isHealthy: Boolean
            get() = this == CONNECTED

        override fun toString(): String = value

        companion object {
            fun of(state: SnmpAgentConnection.State): Status = entries.first {
                it.connectionState == state
            }
        }
    }
}
