package com.mussonindustrial.embr.snmp.agents.adaptation

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.requests.OidQuarantine
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentConnection
import com.mussonindustrial.embr.snmp.util.Backoff
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

class SnmpAgentAdaptation(
    private val client: SnmpAgentClient,
    private val rediscoveryBackoff: Backoff = SnmpAgentProfile.REDISCOVERY_BACKOFF,
) : SnmpAgentConnection.ReconnectListener {

    private val logger = client.logger.createSubLogger(SnmpAgentAdaptation::class.java)
    private var scheduledRediscovery: ScheduledFuture<*>? = null
    private var nextRediscoveryBackoff: Backoff? = null
    private var lastRediscoveryRequest = Instant.MIN

    val profile: SnmpAgentProfile
        get() = client.profile

    val quarantine: OidQuarantine
        get() = client.quarantine

    init {
        client.connection.addReconnectListener(this)
    }

    fun observe(observation: SnmpAgentObservation) = SNMP_AGENT_RULES.respond(this, observation)

    override fun onReconnected() = observe(SnmpAgentObservation.AgentReconnected)

    fun note(message: String) = logger.debug(message)

    fun inform(message: String) = logger.info(message)

    fun rediscoverNow(reason: String) {
        note("Discovering capabilities because $reason.")
        client.capabilities.discover()
    }

    @Synchronized
    fun rediscoverAfterBackoff(reason: String) {
        if (scheduledRediscovery?.isDone == false) return
        val now = client.scheduler.clock.instant()
        if (lastRediscoveryRequest.plus(rediscoveryBackoff.maximum).isBefore(now)) {
            nextRediscoveryBackoff = null
        }
        lastRediscoveryRequest = now
        val delay = nextRediscoveryBackoff?.wait ?: Duration.ZERO
        note("Rediscovering capabilities in $delay because $reason.")
        scheduledRediscovery =
            client.executor.schedule(
                { client.capabilities.discover() },
                delay.toMillis(),
                TimeUnit.MILLISECONDS,
            )
        nextRediscoveryBackoff = nextRediscoveryBackoff?.next() ?: rediscoveryBackoff
    }

    @Synchronized
    fun shutdown() {
        scheduledRediscovery?.cancel(false)
    }
}
