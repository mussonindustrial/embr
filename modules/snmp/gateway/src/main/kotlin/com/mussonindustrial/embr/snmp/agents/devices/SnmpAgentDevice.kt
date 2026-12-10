package com.mussonindustrial.embr.snmp.agents.devices

import com.inductiveautomation.ignition.gateway.opcua.server.api.Device
import com.mussonindustrial.embr.snmp.agents.channel.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentContext
import com.mussonindustrial.embr.snmp.agents.discovery.OidDiscovery
import com.mussonindustrial.embr.snmp.agents.objects.ObjectModel
import com.mussonindustrial.embr.snmp.agents.scheduling.AgentConnection
import com.mussonindustrial.embr.snmp.agents.scheduling.AgentRequestScheduler
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import org.eclipse.milo.opcua.sdk.server.AddressSpaceFragment
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode

interface SnmpAgentDevice : AddressSpaceFragment, Device {

    val context: SnmpAgentContext<*>
    val status: Status
    val model: ObjectModel
    val profile: SnmpAgentProfile
    val discovery: OidDiscovery
    val scheduler: AgentRequestScheduler

    fun read(reads: List<Oid>): List<OidValue<DataValue>>

    fun write(writes: List<Pair<Oid, Any?>>): List<OidValue<StatusCode>>

    fun walk(roots: List<Oid>): List<OidValue<DataValue>>

    fun readTable(
        columns: List<Oid>,
        lowerBoundIndex: Oid?,
        upperBoundIndex: Oid?,
    ): List<List<OidValue<DataValue>>>

    fun stripDeviceName(nodeId: NodeId): String {
        val id = nodeId.identifier.toString()
        val name = "[${context.deviceContext.name}]"
        return id.substring(id.indexOf(name) + name.length)
    }

    enum class Status(private val value: String, val connectionState: AgentConnection.State?) {
        CONNECTING("Connecting", AgentConnection.State.CONNECTING),
        CONNECTED("Connected", AgentConnection.State.CONNECTED),
        RECONNECT_WAIT("ReconnectWait", AgentConnection.State.RECONNECT_WAIT),
        RECONNECTING("Reconnecting", AgentConnection.State.RECONNECTING),
        FAULTED("Faulted", null);

        val isHealthy: Boolean
            get() = this == CONNECTED

        override fun toString(): String = value

        companion object {
            fun of(state: AgentConnection.State): Status = entries.first {
                it.connectionState == state
            }
        }
    }
}
