package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.model.WellKnownOids
import com.mussonindustrial.embr.snmp.util.completed
import com.mussonindustrial.embr.snmp.util.searchLargestAccepted
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.mp.SnmpConstants

class GetBulkDiscovery(private val client: SnmpAgentClient) {

    fun discover(sizes: PduSizeDiscovery.Sizes): CompletableFuture<SnmpAgentProfile.Capabilities?> {
        val unsupported = capabilities(sizes, supportsGetBulk = false, maxRepetitions = 1)
        if (client.readTarget.version == SnmpConstants.version1) return completed(unsupported)
        return isUsable(bulkProbe(1)).thenCompose { usesOne ->
            if (usesOne) largestRepetitions().thenApply { capabilities(sizes, true, it) }
            else isUsable(nextProbe()).thenApply { if (it) unsupported else null }
        }
    }

    private fun capabilities(
        sizes: PduSizeDiscovery.Sizes,
        supportsGetBulk: Boolean,
        maxRepetitions: Int,
    ) =
        SnmpAgentProfile.Capabilities(
            sizes.maxRequestPduSize,
            sizes.maxResponsePduSize,
            sizes.maxBindings,
            supportsGetBulk,
            maxRepetitions,
        )

    private fun largestRepetitions(): CompletableFuture<Int> =
        searchLargestAccepted(1, 1, 2, MAX_REPETITIONS) { repetitions ->
            isUsable(bulkProbe(repetitions)).thenApply { usable -> repetitions.takeIf { usable } }
        }

    private fun bulkProbe(repetitions: Int): PDU =
        client.createReadPdu(PDU.GETBULK, listOf(WellKnownOids.SYSTEM), repetitions)

    private fun nextProbe(): PDU = client.createReadPdu(PDU.GETNEXT, listOf(WellKnownOids.SYSTEM))

    private fun isUsable(probe: PDU): CompletableFuture<Boolean> =
        client.probe(probe).thenApply { it.usableResponse != null }

    private companion object {
        const val MAX_REPETITIONS = SnmpAgentProfile.MAX_BULK_REPETITIONS
    }
}
