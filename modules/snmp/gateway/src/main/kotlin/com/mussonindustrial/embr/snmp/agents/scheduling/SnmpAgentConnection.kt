package com.mussonindustrial.embr.snmp.agents.scheduling

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList

class SnmpAgentConnection(private val clock: Clock) {

    private var consecutiveUnansweredRequests = 0
    private var waitUntil: Instant? = null
    private var isReconnecting = false
    private var hasAnswered = false
    private var reconnectWait = INITIAL_RECONNECT_WAIT
    private val reconnectListeners = CopyOnWriteArrayList<ReconnectListener>()

    val state: State
        @Synchronized get() = currentState()

    fun addReconnectListener(listener: ReconnectListener) {
        reconnectListeners += listener
    }

    fun admit(mayReconnect: Boolean): Admission = transition {
        val until = waitUntil ?: return@transition Admission.ADMITTED
        if (!mayReconnect || isReconnecting || clock.instant().isBefore(until)) {
            return@transition Admission.REJECTED
        }
        isReconnecting = true
        Admission.RECONNECT_ATTEMPT
    }

    fun recordResponse() = transition {
        hasAnswered = true
        consecutiveUnansweredRequests = 0
        waitUntil = null
        isReconnecting = false
        reconnectWait = INITIAL_RECONNECT_WAIT
    }

    fun recordNoResponse(admission: Admission) = transition {
        if (admission == Admission.RECONNECT_ATTEMPT) {
            isReconnecting = false
            reconnectWait = minOf(reconnectWait.multipliedBy(2), MAXIMUM_RECONNECT_WAIT)
            startReconnectWait()
            return@transition
        }
        consecutiveUnansweredRequests++
        if (waitUntil == null && consecutiveUnansweredRequests >= UNANSWERED_REQUESTS_BEFORE_WAIT) {
            startReconnectWait()
        }
    }

    private fun <T> transition(change: () -> T): T {
        val before: State
        val after: State
        val result: T
        synchronized(this) {
            before = currentState()
            result = change()
            after = currentState()
        }
        if (before.isWaitingToReconnect && after == State.CONNECTED) {
            reconnectListeners.forEach { it.onReconnected() }
        }
        return result
    }

    private fun currentState(): State =
        when {
            waitUntil != null && isReconnecting -> State.RECONNECTING
            waitUntil != null -> State.RECONNECT_WAIT
            hasAnswered -> State.CONNECTED
            else -> State.CONNECTING
        }

    private fun startReconnectWait() {
        waitUntil = clock.instant().plus(reconnectWait)
    }

    enum class State {
        CONNECTING,
        CONNECTED,
        RECONNECT_WAIT,
        RECONNECTING;

        val isWaitingToReconnect: Boolean
            get() = this == RECONNECT_WAIT || this == RECONNECTING
    }

    enum class Admission {
        ADMITTED,
        RECONNECT_ATTEMPT,
        REJECTED,
    }

    companion object {
        const val UNANSWERED_REQUESTS_BEFORE_WAIT = 3
        val INITIAL_RECONNECT_WAIT: Duration = Duration.ofSeconds(5)
        val MAXIMUM_RECONNECT_WAIT: Duration = Duration.ofSeconds(60)
    }

    interface ReconnectListener {
        fun onReconnected()
    }
}
