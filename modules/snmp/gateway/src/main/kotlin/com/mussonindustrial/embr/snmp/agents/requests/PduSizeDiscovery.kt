package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.util.completed
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicReference
import org.snmp4j.PDU
import org.snmp4j.mp.SnmpConstants
import org.snmp4j.smi.VariableBinding

class PduSizeDiscovery(private val client: SnmpAgentClient) {

    private val logger = client.logger.createSubLogger(PduSizeDiscovery::class.java)
    private val running = AtomicReference<CompletableFuture<Unit>?>()

    @Volatile
    var isComplete = false
        private set

    fun discoverIfNeeded(): CompletableFuture<Unit> {
        if (isComplete) return completed(Unit)

        val discovery = CompletableFuture<Unit>()
        if (!running.compareAndSet(null, discovery)) return running.get() ?: completed(Unit)

        findLargestAcceptedProbe().whenComplete { largestAccepted, _ ->
            applyDiscovery(largestAccepted)
            running.set(null)
            discovery.complete(Unit)
        }
        return discovery
    }

    private fun applyDiscovery(largestAccepted: ProbeOutcome.Accepted?) {
        if (largestAccepted == null) {
            logger.info("PDU size discovery skipped: the agent did not respond. Will retry.")
            return
        }
        client.profile.useDiscoveredSizes(
            largestAccepted.requestSize,
            largestAccepted.responseSize,
        )
        isComplete = true
        logger.debug("Discovered PDU sizes: $largestAccepted")
    }

    private fun findLargestAcceptedProbe(): CompletableFuture<ProbeOutcome.Accepted?> =
        send(createProbe(0)).thenCompose { first ->
            if (first !is ProbeOutcome.Accepted) return@thenCompose completed(null)
            search(first, first.requestSize + 1, client.readTarget.maxSizeRequestPDU)
        }

    private fun search(
        largestAccepted: ProbeOutcome.Accepted,
        low: Int,
        high: Int,
    ): CompletableFuture<ProbeOutcome.Accepted?> {
        if (low > high) return completed(largestAccepted)

        val candidateSize = (low + high) / 2
        return send(createProbe(candidateSize)).thenCompose { outcome ->
            when (outcome) {
                is ProbeOutcome.Accepted -> search(outcome, candidateSize + 1, high)
                ProbeOutcome.Rejected -> search(largestAccepted, low, candidateSize - 1)
            }
        }
    }

    private fun createProbe(maxSize: Int): PDU {
        val probe = client.createReadPdu(PDU.GET)
        do {
            probe.add(VariableBinding(SnmpConstants.sysObjectID))
        } while (probe.berLength <= maxSize)

        if (probe.size() > 1) probe.trim()
        return probe
    }

    private fun send(probe: PDU): CompletableFuture<ProbeOutcome> {
        val probeTarget = client.readTarget.duplicate().apply { retries = 0 }
        return client
            .send(probe, probeTarget, RequestPriority.BACKGROUND, mayGoUnanswered = true)
            .thenApply { response ->
                if (response == null || response.errorStatus != PDU.noError) {
                    ProbeOutcome.Rejected
                } else {
                    ProbeOutcome.Accepted(probe.berLength, response.berLength)
                }
            }
    }

    private sealed interface ProbeOutcome {
        data class Accepted(val requestSize: Int, val responseSize: Int) : ProbeOutcome

        data object Rejected : ProbeOutcome
    }
}
