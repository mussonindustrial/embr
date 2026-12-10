package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentContext
import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentProfile
import org.snmp4j.PDU
import org.snmp4j.mp.SnmpConstants
import org.snmp4j.smi.VariableBinding

class PduSizeDiscovery(
    private val context: SnmpAgentContext<*>,
    private val profile: SnmpAgentProfile,
) {
    private val logger = context.logger.createSubLogger(PduSizeDiscovery::class.java)

    @Volatile
    var isComplete = false
        private set

    @Synchronized
    fun discoverIfNeeded() {
        if (isComplete) return

        val largestAccepted = findLargestAcceptedProbe()
        if (largestAccepted == null) {
            logger.info("PDU size discovery skipped: the agent did not respond. Will retry.")
            return
        }

        profile.useDiscoveredSizes(largestAccepted.requestSize, largestAccepted.responseSize)
        isComplete = true
        logger.debug("Discovered PDU sizes: $largestAccepted")
    }

    private fun findLargestAcceptedProbe(): ProbeOutcome.Accepted? {
        var largestAccepted = send(createProbe(0)) as? ProbeOutcome.Accepted ?: return null
        var low = largestAccepted.requestSize + 1
        var high = context.readTarget.maxSizeRequestPDU

        while (low <= high) {
            val candidateSize = (low + high) / 2
            when (val outcome = send(createProbe(candidateSize))) {
                is ProbeOutcome.Accepted -> {
                    largestAccepted = outcome
                    low = candidateSize + 1
                }
                ProbeOutcome.Rejected -> high = candidateSize - 1
            }
        }

        return largestAccepted
    }

    private fun createProbe(maxSize: Int): PDU {
        val probe = context.pduFactory.createPDU(context.readTarget).apply { type = PDU.GET }
        do {
            probe.add(VariableBinding(SnmpConstants.sysObjectID))
        } while (probe.berLength <= maxSize)

        if (probe.size() > 1) probe.trim()
        return probe
    }

    private fun send(probe: PDU): ProbeOutcome {
        val response =
            try {
                context.snmp.send(probe, probeTarget()).response
            } catch (_: Exception) {
                null
            }

        if (response == null || response.errorStatus != PDU.noError) return ProbeOutcome.Rejected
        return ProbeOutcome.Accepted(probe.berLength, response.berLength)
    }

    private fun probeTarget() = context.readTarget.duplicate().apply { retries = 0 }

    private sealed interface ProbeOutcome {
        data class Accepted(val requestSize: Int, val responseSize: Int) : ProbeOutcome

        data object Rejected : ProbeOutcome
    }
}
