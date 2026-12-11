package com.mussonindustrial.embr.snmp.agents.capabilities

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEventBus
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentChannel
import com.mussonindustrial.embr.snmp.util.completed
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicReference

class SnmpAgentCapabilityDiscovery(
    channel: SnmpAgentChannel,
    private val events: SnmpAgentEventBus,
    logger: LoggerEx,
) {

    private val sizes = SnmpAgentPduSizeDiscovery(channel)
    private val getBulk = SnmpAgentGetBulkDiscovery(channel)
    private val running = AtomicReference<CompletableFuture<Unit>?>()
    private val logger = logger.createSubLogger(SnmpAgentCapabilityDiscovery::class.java)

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
            logger.info(
                "Capability discovery got no answer; it runs again once the agent reconnects.",
            )
            return
        }
        events.publish(SnmpAgentEvent.CapabilitiesDiscovered(capabilities))
        isComplete = true
    }
}
