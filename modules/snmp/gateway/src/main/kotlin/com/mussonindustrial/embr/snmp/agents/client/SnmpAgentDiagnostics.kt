package com.mussonindustrial.embr.snmp.agents.client

import com.mussonindustrial.embr.snmp.agents.connection.SnmpAgentConnection
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentAdaptationLog
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentStateKey
import com.mussonindustrial.embr.snmp.agents.flow.SnmpAgentLoad

interface SnmpAgentDiagnostics {

    val connectionState: SnmpAgentConnection.State

    val load: SnmpAgentLoad.Snapshot

    val queuedRequests: Int

    val mergedRequests: Long

    val adaptations: SnmpAgentAdaptationLog

    fun stateOf(key: SnmpAgentStateKey): Any?
}
