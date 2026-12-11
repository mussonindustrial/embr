package com.mussonindustrial.embr.snmp.agents.scheduling

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.util.Backoff
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList

class SnmpAgentConnection(
    private val clock: Clock,
    private val initialReconnectBackoff: Backoff,
) {

    private var consecutiveUnansweredRequests = 0
    private var waitUntil: Instant? = null
    private var isReconnecting = false
    private var hasAnswered = false
    private var reconnectBackoff = initialReconnectBackoff
    private var answeredCount = 0L
    private val reconnectListeners = CopyOnWriteArrayList<ReconnectListener>()

    val state: State
        @Synchronized get() = currentState()

    val isAdmittingRequests: Boolean
        @Synchronized get() = waitUntil == null

    val answeredRequests: Long
        @Synchronized get() = answeredCount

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
        answeredCount++
        hasAnswered = true
        consecutiveUnansweredRequests = 0
        waitUntil = null
        isReconnecting = false
        reconnectBackoff = reconnectBackoff.reset()
    }

    fun recordNoResponse() = transition {
        consecutiveUnansweredRequests++
        if (
            waitUntil == null &&
                consecutiveUnansweredRequests >=
                    SnmpAgentProfile.UNANSWERED_REQUESTS_BEFORE_RECONNECT
        ) {
            startReconnectWait()
        }
    }

    fun recordReconnectFailed() = transition {
        isReconnecting = false
        reconnectBackoff = reconnectBackoff.next()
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
        waitUntil = clock.instant().plus(reconnectBackoff.wait)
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
}
