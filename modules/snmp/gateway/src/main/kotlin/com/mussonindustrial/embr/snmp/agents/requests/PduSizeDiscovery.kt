package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestOutcome
import com.mussonindustrial.embr.snmp.model.WellKnownOids
import com.mussonindustrial.embr.snmp.util.completed
import com.mussonindustrial.embr.snmp.util.searchLargestAccepted
import com.mussonindustrial.embr.snmp.util.toSnmp4j
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicBoolean
import org.snmp4j.PDU
import org.snmp4j.smi.VariableBinding

class PduSizeDiscovery(private val client: SnmpAgentClient) {

    fun discover(): CompletableFuture<Sizes?> {
        val hasSilentRejection = AtomicBoolean(false)
        return send(createProbe(0)).thenCompose { first ->
            if (first !is ProbeOutcome.Accepted) return@thenCompose completed(null)
            searchLargestAccepted(
                    first,
                    first.requestSize,
                    SnmpAgentProfile.STARTING_PDU_SIZE,
                    client.readTarget.maxSizeRequestPDU,
                ) { size ->
                    send(createProbe(size)).thenApply { outcome ->
                        if (outcome is ProbeOutcome.Rejected && !outcome.isTooBig) {
                            hasSilentRejection.set(true)
                        }
                        outcome as? ProbeOutcome.Accepted
                    }
                }
                .thenApply { sizesOf(it, hasSilentRejection.get()) }
        }
    }

    private fun sizesOf(largest: ProbeOutcome.Accepted, hasSilentRejection: Boolean): Sizes {
        val limitsBindings =
            hasSilentRejection || largest.requestSize < SnmpAgentProfile.MINIMUM_PDU_SIZE
        return Sizes(
            largest.requestSize,
            largest.responseSize,
            if (limitsBindings) largest.bindings else SnmpAgentProfile.UNLIMITED_BINDINGS,
        )
    }

    private fun createProbe(maxSize: Int): PDU {
        val probe = client.createReadPdu(PDU.GET)
        do {
            probe.add(VariableBinding(WellKnownOids.SYS_OBJECT_ID.toSnmp4j()))
        } while (probe.berLength <= maxSize)

        if (probe.size() > 1) probe.trim()
        return probe
    }

    private fun send(probe: PDU): CompletableFuture<ProbeOutcome> {
        return client.probe(probe).thenApply { outcome ->
            val response = (outcome as? RequestOutcome.Answered)?.response
            when {
                response == null -> ProbeOutcome.Rejected(isTooBig = false)
                response.errorStatus == PDU.noError ->
                    ProbeOutcome.Accepted(probe.berLength, response.berLength, probe.size())
                else -> ProbeOutcome.Rejected(response.errorStatus == PDU.tooBig)
            }
        }
    }

    data class Sizes(val maxRequestPduSize: Int, val maxResponsePduSize: Int, val maxBindings: Int)

    private sealed interface ProbeOutcome {
        data class Accepted(val requestSize: Int, val responseSize: Int, val bindings: Int) :
            ProbeOutcome

        data class Rejected(val isTooBig: Boolean) : ProbeOutcome
    }
}
