package com.mussonindustrial.embr.snmp.agents.capabilities

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.AgentReconnected
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.AgentStarted
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.CapabilityLowered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEventHandler
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentHandlers.Companion.handlers
import com.mussonindustrial.embr.snmp.util.Backoff
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

class SnmpAgentRediscovery(
    private val capabilities: SnmpAgentCapabilityDiscovery,
    private val executor: ScheduledExecutorService,
    private val clock: Clock,
    logger: LoggerEx,
    private val backoff: Backoff = BACKOFF,
) : SnmpAgentEventHandler {
    private val logger = logger.createSubLogger(SnmpAgentRediscovery::class.java)
    private var scheduled: ScheduledFuture<*>? = null
    private var nextBackoff: Backoff? = null
    private var lastRequest = Instant.MIN

    override val handlers =
        handlers(this) {
            on<AgentStarted> { now("the agent started") }
            on<AgentReconnected> { now("the agent reconnected") }
            on<CapabilityLowered> { afterBackoff(it.because) }
        }

    @Synchronized
    fun shutdown() {
        scheduled?.cancel(false)
    }

    private fun now(because: String) {
        logger.debug("Discovering capabilities because $because.")
        capabilities.discover()
    }

    private fun afterBackoff(because: String) {
        if (scheduled?.isDone == false) return
        val now = clock.instant()
        if (lastRequest.plus(backoff.maximum).isBefore(now)) nextBackoff = null
        lastRequest = now
        val delay = nextBackoff?.wait ?: Duration.ZERO
        logger.debug("Rediscovering capabilities in $delay because $because.")
        scheduled =
            executor.schedule(
                { capabilities.discover() },
                delay.toMillis(),
                TimeUnit.MILLISECONDS,
            )
        nextBackoff = nextBackoff?.next() ?: backoff
    }

    companion object {
        val BACKOFF = Backoff(Duration.ofMinutes(10), Duration.ofHours(4))
    }
}
