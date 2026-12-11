package com.mussonindustrial.embr.snmp.agents.events

import com.mussonindustrial.embr.snmp.agents.capabilities.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestOutcome
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import java.time.Duration

sealed interface SnmpAgentEvent {

    sealed interface Lifecycle : SnmpAgentEvent

    data object AgentStarted : Lifecycle

    data object AgentReconnected : Lifecycle

    sealed interface Capability : SnmpAgentEvent

    data class CapabilitiesDiscovered(val capabilities: SnmpAgentProfile.Capabilities) : Capability

    data class ResponseTooBig(val estimatedSize: Int, val bindings: Int) : Capability

    data object OnlySingleOidsAnswered : Capability

    data object GetBulkFailedWhereGetNextAnswered : Capability

    data class CapabilityLowered(val because: String) : Capability

    data class BatchUnansweredWhereSinglesAnswered(
        val estimatedResponseSize: Int,
        val bindings: Int,
    ) : Capability

    data class LossAboveSize(val size: Int) : Capability

    sealed interface Values : SnmpAgentEvent

    data class ValuesRead(val values: List<OidValue<SnmpResult>>) : Values

    sealed interface Traffic : SnmpAgentEvent

    data class RequestCompleted(
        val type: Int,
        val outcome: RequestOutcome,
        val roundTrip: Duration,
        val isTentative: Boolean,
        val overlapped: Boolean,
        val othersWaiting: Boolean,
    ) : Traffic

    data class PollCompleted(val isOverloaded: Boolean) : Traffic

    sealed interface Connection : SnmpAgentEvent

    data object ReconnectWaitStarted : Connection

    data object ReconnectAttempted : Connection

    data object ReconnectProbeAnswered : Connection

    data object ReconnectProbeUnanswered : Connection

    sealed interface PerOid : SnmpAgentEvent {
        val oid: Oid
    }

    data class OidFailedAlone(override val oid: Oid, val result: SnmpResult) : PerOid

    data class OidMissingAlone(override val oid: Oid) : PerOid

    data class OidAnsweredAlone(override val oid: Oid) : PerOid
}
