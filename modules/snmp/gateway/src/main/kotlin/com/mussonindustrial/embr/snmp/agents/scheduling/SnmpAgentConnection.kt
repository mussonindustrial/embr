package com.mussonindustrial.embr.snmp.agents.scheduling

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList

class SnmpAgentConnection(
    private val clock: Clock,
    private val initialReconnectWait: Duration,
    private val maximumReconnectWait: Duration,
) {

    private var consecutiveUnansweredRequests = 0
    private var waitUntil: Instant? = null
    private var isReconnecting = false
    private var hasAnswered = false
    private var reconnectWait = initialReconnectWait
    private val reconnectListeners = CopyOnWriteArrayList<ReconnectListener>()

    val state: State
        @Synchronized get() = currentState()

    val isAdmittingRequests: Boolean
        @Synchronized get() = waitUntil == null

    fun addReconnectListener(listener: ReconnectListener) {
        reconnectListeners += listener
    }

    @Synchronized
    fun timeUntilReconnect(): Duration? {
        val until = waitUntil ?: return null
        if (isReconnecting) return null
        return maxOf(Duration.ZERO, Duration.between(clock.instant(), until))
    }

    fun beginReconnect(): Boolean = transition {
        val until = waitUntil
        if (until == null || isReconnecting || clock.instant().isBefore(until)) {
            return@transition false
        }
        isReconnecting = true
        true
    }

    fun recordResponse() = transition {
        hasAnswered = true
        consecutiveUnansweredRequests = 0
        waitUntil = null
        isReconnecting = false
        reconnectWait = initialReconnectWait
    }

    fun recordNoResponse() = transition {
        consecutiveUnansweredRequests++
        if (waitUntil == null && consecutiveUnansweredRequests >= UNANSWERED_REQUESTS_BEFORE_WAIT) {
            startReconnectWait()
        }
    }

    fun recordReconnectFailed() = transition {
        isReconnecting = false
        reconnectWait = minOf(reconnectWait.multipliedBy(2), maximumReconnectWait)
        startReconnectWait()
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

    interface ReconnectListener {
        fun onReconnected()
    }

    companion object {
        const val UNANSWERED_REQUESTS_BEFORE_WAIT = 3
    }
}
