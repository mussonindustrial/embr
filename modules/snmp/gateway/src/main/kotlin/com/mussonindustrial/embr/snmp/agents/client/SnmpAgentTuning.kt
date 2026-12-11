package com.mussonindustrial.embr.snmp.agents.client

import com.mussonindustrial.embr.snmp.agents.connection.SnmpAgentConnection
import com.mussonindustrial.embr.snmp.agents.flow.SnmpAgentConcurrency
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentRequestScheduler
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.WellKnownOids
import com.mussonindustrial.embr.snmp.util.Backoff
import java.time.Duration

data class SnmpAgentTuning(
    val initialInFlight: Int = SnmpAgentConcurrency.INITIAL_REQUESTS_IN_FLIGHT,
    val maxInFlight: Int = SnmpAgentConcurrency.MAX_REQUESTS_IN_FLIGHT,
    val concurrencyProbeBackoff: Backoff = SnmpAgentConcurrency.PROBE_BACKOFF,
    val minBackgroundInterval: Duration = SnmpAgentRequestScheduler.MIN_BACKGROUND_INTERVAL,
    val reconnectBackoff: Backoff = SnmpAgentConnection.RECONNECT_BACKOFF,
    val reconnectProbe: Oid = WellKnownOids.SYS_OBJECT_ID,
)
