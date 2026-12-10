package com.mussonindustrial.embr.snmp.agents.scheduling

import java.time.Clock
import java.time.Duration
import java.time.Instant

class CircuitBreaker(private val clock: Clock) {

    private var consecutiveNoResponses = 0
    private var openUntil: Instant? = null
    private var isProbing = false
    private var backoff = INITIAL_BACKOFF

    val isOpen: Boolean
        @Synchronized get() = openUntil != null

    @Synchronized
    fun admit(mayProbe: Boolean): Admission {
        val until = openUntil ?: return Admission.Admitted
        if (!mayProbe || isProbing || clock.instant().isBefore(until)) return Admission.Rejected
        isProbing = true
        return Admission.Probe
    }

    @Synchronized
    fun recordResponse() {
        consecutiveNoResponses = 0
        openUntil = null
        isProbing = false
        backoff = INITIAL_BACKOFF
    }

    @Synchronized
    fun recordNoResponse(admission: Admission) {
        if (admission == Admission.Probe) {
            isProbing = false
            backoff = minOf(backoff.multipliedBy(2), MAXIMUM_BACKOFF)
            open()
            return
        }
        consecutiveNoResponses++
        if (openUntil == null && consecutiveNoResponses >= FAILURE_THRESHOLD) open()
    }

    private fun open() {
        openUntil = clock.instant().plus(backoff)
    }

    enum class Admission {
        Admitted,
        Probe,
        Rejected,
    }

    companion object {
        const val FAILURE_THRESHOLD = 3
        val INITIAL_BACKOFF: Duration = Duration.ofSeconds(5)
        val MAXIMUM_BACKOFF: Duration = Duration.ofSeconds(60)
    }
}
