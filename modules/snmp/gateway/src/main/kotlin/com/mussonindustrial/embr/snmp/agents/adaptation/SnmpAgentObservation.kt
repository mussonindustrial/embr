package com.mussonindustrial.embr.snmp.agents.adaptation

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.requests.SnmpResult
import com.mussonindustrial.embr.snmp.model.Oid

sealed interface SnmpAgentObservation {

    data object AgentStarted : SnmpAgentObservation

    data object AgentReconnected : SnmpAgentObservation

    data class CapabilitiesDiscovered(val capabilities: SnmpAgentProfile.Capabilities) :
        SnmpAgentObservation

    data object CapabilityDiscoveryUnanswered : SnmpAgentObservation

    data class ResponseTooBig(val estimatedSize: Int, val bindings: Int) : SnmpAgentObservation

    data object OnlySingleOidsAnswered : SnmpAgentObservation

    data object GetBulkFailedWhereGetNextAnswered : SnmpAgentObservation

    data class OidFailedAlone(val oid: Oid, val result: SnmpResult) : SnmpAgentObservation

    data class OidMissingAlone(val oid: Oid) : SnmpAgentObservation

    data class QuarantinedOidAnswered(val oid: Oid) : SnmpAgentObservation
}
