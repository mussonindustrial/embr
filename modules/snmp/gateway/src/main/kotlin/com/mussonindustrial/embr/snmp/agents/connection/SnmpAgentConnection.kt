package com.mussonindustrial.embr.snmp.agents.connection

import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.AgentReconnected
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ReconnectAttempted
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ReconnectProbeAnswered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ReconnectProbeUnanswered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ReconnectWaitStarted
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.RequestCompleted
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentHandlers.Companion.handlers
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentHandlers.Output
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentState
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentStateKey
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentStateOwner
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestOutcome
import com.mussonindustrial.embr.snmp.util.Backoff
import java.time.Clock
import java.time.Duration
import java.time.Instant

class SnmpAgentConnection(
    private val clock: Clock,
    private val initialReconnectBackoff: Backoff,
) : SnmpAgentStateOwner {

    private val status = SnmpAgentState(SnmpAgentStateKey.CONNECTION, State.CONNECTING)
    private var consecutiveUnansweredRequests = 0
    private var waitUntil: Instant? = null
    private var reconnectBackoff = initialReconnectBackoff
    private var answeredCount = 0L

    override val owns = listOf(status)

    override val handlers =
        handlers(this) {
            on<RequestCompleted> { completed(it) }
            on<ReconnectAttempted> { attempted() }
            on<ReconnectProbeAnswered> { answered("the reconnect probe answered") }
            on<ReconnectProbeUnanswered> { reconnectFailed() }
        }

    val state: State
        get() = status.value

    val isAdmittingRequests: Boolean
        get() = !state.isWaitingToReconnect

    val answeredRequests: Long
        @Synchronized get() = answeredCount

    @Synchronized
    fun timeUntilReconnect(): Duration? {
        val until = waitUntil ?: return null
        if (state != State.RECONNECT_WAIT) return null
        return maxOf(Duration.ZERO, Duration.between(clock.instant(), until))
    }

    private fun Output.completed(event: RequestCompleted) {
        val outcome = event.outcome
        when {
            outcome is RequestOutcome.Answered -> answered("the agent answered")
            outcome is RequestOutcome.Unanswered &&
                !event.isTentative &&
                !outcome.agentAnsweredMeanwhile -> unanswered()
        }
    }

    private fun Output.answered(because: String) {
        val before = state
        answeredCount++
        consecutiveUnansweredRequests = 0
        waitUntil = null
        reconnectBackoff = reconnectBackoff.reset()
        update(status, State.CONNECTED, because)
        if (before.isWaitingToReconnect) publish(AgentReconnected)
    }

    private fun Output.unanswered() {
        consecutiveUnansweredRequests++
        val limit = UNANSWERED_REQUESTS_BEFORE_RECONNECT
        if (state.isWaitingToReconnect || consecutiveUnansweredRequests < limit) return
        startReconnectWait()
        update(status, State.RECONNECT_WAIT, "$limit requests in a row went unanswered")
    }

    private fun Output.attempted() {
        val until = waitUntil ?: return
        if (state != State.RECONNECT_WAIT || clock.instant().isBefore(until)) return
        update(status, State.RECONNECTING)
    }

    private fun Output.reconnectFailed() {
        if (state != State.RECONNECTING) return
        reconnectBackoff = reconnectBackoff.next()
        startReconnectWait()
        update(status, State.RECONNECT_WAIT)
    }

    private fun Output.startReconnectWait() {
        waitUntil = clock.instant().plus(reconnectBackoff.wait)
        publish(ReconnectWaitStarted)
    }

    enum class State {
        CONNECTING,
        CONNECTED,
        RECONNECT_WAIT,
        RECONNECTING;

        val isWaitingToReconnect: Boolean
            get() = this == RECONNECT_WAIT || this == RECONNECTING
    }

    companion object {
        const val UNANSWERED_REQUESTS_BEFORE_RECONNECT = 3
        val RECONNECT_BACKOFF = Backoff(Duration.ofSeconds(5), Duration.ofSeconds(60))
    }
}
