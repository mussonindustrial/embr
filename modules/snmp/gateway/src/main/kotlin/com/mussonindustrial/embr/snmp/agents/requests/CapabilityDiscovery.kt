package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.util.completed
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicReference

class CapabilityDiscovery(private val client: SnmpAgentClient) {

    private val sizes = PduSizeDiscovery(client)
    private val getBulk = GetBulkDiscovery(client)
    private val running = AtomicReference<CompletableFuture<Unit>?>()

    @Volatile
    var isComplete = false
        private set

    fun current(): CompletableFuture<Unit> = running.get() ?: completed(Unit)

    fun discover(): CompletableFuture<Unit> {
        val discovery = CompletableFuture<Unit>()
        if (!running.compareAndSet(null, discovery)) return current()

        discoverCapabilities().whenComplete { capabilities, _ ->
            apply(capabilities)
            running.set(null)
            discovery.complete(Unit)
        }
        return discovery
    }

    private fun discoverCapabilities(): CompletableFuture<SnmpAgentProfile.Capabilities?> =
        sizes.discover().thenCompose { discovered ->
            discovered?.let { getBulk.discover(it) } ?: completed(null)
        }

    private fun apply(capabilities: SnmpAgentProfile.Capabilities?) {
        if (capabilities == null) {
            client.adaptation.observe(SnmpAgentObservation.CapabilityDiscoveryUnanswered)
            return
        }
        client.adaptation.observe(SnmpAgentObservation.CapabilitiesDiscovered(capabilities))
        isComplete = true
    }
}
