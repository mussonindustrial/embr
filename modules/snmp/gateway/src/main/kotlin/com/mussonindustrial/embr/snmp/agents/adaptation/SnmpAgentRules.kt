package com.mussonindustrial.embr.snmp.agents.adaptation

import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.AgentReconnected
import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.AgentStarted
import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.CapabilitiesDiscovered
import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.CapabilityDiscoveryUnanswered
import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.GetBulkFailedWhereGetNextAnswered
import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.OidFailedAlone
import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.OidMissingAlone
import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.OnlySingleOidsAnswered
import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.QuarantinedOidAnswered
import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.ResponseTooBig
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.requests.SnmpResult
import com.mussonindustrial.embr.snmp.util.rules

val SNMP_AGENT_RULES =
    rules<SnmpAgentAdaptation, SnmpAgentObservation> {
        on<AgentStarted> { rediscoverNow("the agent started") }

        on<AgentReconnected> { rediscoverNow("the agent reconnected") }

        on<CapabilitiesDiscovered> {
            profile.use(it.capabilities)
            note("Discovered capabilities: ${it.capabilities}")
        }

        on<CapabilityDiscoveryUnanswered> {
            inform("Capability discovery got no answer; it runs again once the agent reconnects.")
        }

        on<ResponseTooBig> {
            val limitedBindings =
                it.estimatedSize <= SnmpAgentProfile.MINIMUM_PDU_SIZE &&
                    it.bindings > 1 &&
                    profile.limitBindingsPerRequest(it.bindings / 2)
            val limitedSize = profile.limitResponseSize(it.estimatedSize - 1)
            if (limitedBindings || limitedSize) {
                rediscoverAfterBackoff("the agent said a response was too big")
            }
        }

        on<OnlySingleOidsAnswered> {
            if (profile.limitBindingsPerRequest(1)) {
                rediscoverAfterBackoff("the agent answered only single OIDs")
            }
        }

        on<GetBulkFailedWhereGetNextAnswered> {
            if (profile.disableGetBulk()) {
                rediscoverAfterBackoff("GETBULK failed where GETNEXT was answered")
            }
        }

        on<OidFailedAlone> {
            if (quarantine.hold(it.oid, it.result, SnmpAgentProfile.QUARANTINE_BACKOFF)) {
                note("Quarantined ${it.oid}: ${it.result}")
            }
        }

        on<OidMissingAlone> {
            if (
                quarantine.hold(it.oid, SnmpResult.NotFound, SnmpAgentProfile.MISSING_OID_BACKOFF)
            ) {
                note("Holding back ${it.oid}: the agent does not have it")
            }
        }

        on<QuarantinedOidAnswered> { quarantine.release(it.oid) }
    }
