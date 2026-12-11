package com.mussonindustrial.embr.snmp.agents.flow

import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.PollCompleted
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.RequestCompleted
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEventHandler
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentHandlers.Companion.handlers
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestOutcome
import java.time.Clock
import java.time.Duration
import java.time.Instant

class SnmpAgentLoad(
    private val clock: Clock,
    private val window: Duration = SnmpAgentLoad.WINDOW,
) : SnmpAgentEventHandler {
    private val startedAt = clock.instant()
    private val requests = ArrayDeque<CompletedRequest>()
    private val polls = ArrayDeque<CompletedPoll>()

    override val handlers =
        handlers(this) {
            on<RequestCompleted> { recordRequest(it.outcome, it.roundTrip) }
            on<PollCompleted> { recordPoll(it.isOverloaded) }
        }

    private fun recordRequest(outcome: RequestOutcome, roundTrip: Duration) {
        val now = clock.instant()
        requests += CompletedRequest(now, outcome, roundTrip)
        forgetBefore(now.minus(window))
    }

    private fun recordPoll(isOverloaded: Boolean) {
        val now = clock.instant()
        polls += CompletedPoll(now, isOverloaded)
        forgetBefore(now.minus(window))
    }

    @Synchronized
    fun snapshot(requestSlots: Int): Snapshot {
        val now = clock.instant()
        forgetBefore(now.minus(window))
        val span = minOf(window, Duration.between(startedAt, now)).coerceAtLeast(MINIMUM_SPAN)
        val seconds = span.toMillis() / 1000.0
        val busy = requests.sumOf { it.roundTrip.toNanos() }
        val answered = requests.filter { it.outcome is RequestOutcome.Answered }
        return Snapshot(
            loadPercent = (100.0 * busy / (requestSlots * span.toNanos())).coerceAtMost(100.0),
            overloadPercent = percentOf(polls.count { it.isOverloaded }, polls.size),
            requestsPerSecond = requests.count { it.outcome != RequestOutcome.NotSent } / seconds,
            timeoutsPerSecond =
                requests.count { it.outcome is RequestOutcome.Unanswered } / seconds,
            meanResponseMillis = answered.map { it.roundTrip.toMillis() }.average().orZero(),
            p95ResponseMillis = answered.map { it.roundTrip.toMillis() }.percentile(95),
        )
    }

    private fun forgetBefore(cutoff: Instant) {
        while (requests.firstOrNull()?.completedAt?.isBefore(cutoff) == true) requests.removeFirst()
        while (polls.firstOrNull()?.completedAt?.isBefore(cutoff) == true) polls.removeFirst()
    }

    private fun percentOf(part: Int, whole: Int): Double =
        if (whole == 0) 0.0 else 100.0 * part / whole

    private fun Double.orZero(): Double = if (isNaN()) 0.0 else this

    private fun List<Long>.percentile(percent: Int): Double {
        if (isEmpty()) return 0.0
        val sorted = sorted()
        return sorted[(sorted.size * percent + 99) / 100 - 1].toDouble()
    }

    data class Snapshot(
        val loadPercent: Double,
        val overloadPercent: Double,
        val requestsPerSecond: Double,
        val timeoutsPerSecond: Double,
        val meanResponseMillis: Double,
        val p95ResponseMillis: Double,
    )

    private class CompletedRequest(
        val completedAt: Instant,
        val outcome: RequestOutcome,
        val roundTrip: Duration,
    )

    private class CompletedPoll(val completedAt: Instant, val isOverloaded: Boolean)

    companion object {
        val WINDOW: Duration = Duration.ofMinutes(1)
        val MINIMUM_SPAN: Duration = Duration.ofSeconds(1)
    }
}
