package com.mussonindustrial.embr.snmp.agents.flow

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

class SnmpAgentConcurrency(
    private val clock: Clock,
    initial: Int,
    private val maximum: Int,
    private val probeBackoff: Backoff,
) : SnmpAgentStateOwner {
    private val inFlight =
        SnmpAgentState(SnmpAgentStateKey.REQUESTS_IN_FLIGHT, initial.coerceIn(1, maximum))

    val limit: Int
        get() = inFlight.value

    private val baselines = mutableMapOf<Int, Baseline>()
    private val round = mutableListOf<Double>()
    private var limitedInRound = 0
    private var congestedLimit = Int.MAX_VALUE
    private var backoff = probeBackoff
    private var nextProbe = Instant.MIN

    override val owns = listOf(inFlight)

    override val handlers =
        handlers(this) {
            on<RequestCompleted> { completed(it) }
        }

    private fun Output.completed(event: RequestCompleted) {
        when (val outcome = event.outcome) {
            is RequestOutcome.Answered -> answered(event, outcome.response.size())
            is RequestOutcome.Unanswered ->
                if (event.overlapped) {
                    decreaseTo(limit / 2, "a request went unanswered alongside others")
                }
            RequestOutcome.NotSent -> {}
        }
    }

    private fun Output.answered(event: RequestCompleted, responseBindings: Int) {
        val kind =
            event.type * Int.SIZE_BITS + Int.SIZE_BITS - responseBindings.countLeadingZeroBits()
        val baseline = baselines.getOrPut(kind) { Baseline() }
        if (!event.overlapped) baseline.record(event.roundTrip)
        val unloaded = baseline.fastest ?: return
        round += event.roundTrip.toNanos().toDouble() / unloaded.toNanos().coerceAtLeast(1)
        if (event.othersWaiting) limitedInRound++
        if (round.size >= maxOf(MIN_ROUND_SAMPLES, 2 * limit)) endRound()
    }

    private fun Output.endRound() {
        val queueing = round.sorted()[round.size / 2]
        val wasLimited = 2 * limitedInRound >= round.size
        round.clear()
        limitedInRound = 0
        val times = "%.1f".format(queueing)
        when {
            queueing > CONGESTED ->
                decreaseTo((limit / queueing).toInt(), "responses took ${times}× the unloaded time")
            queueing < UNCONGESTED && wasLimited -> increase(times)
        }
    }

    private fun Output.increase(times: String) {
        if (limit >= maximum) return
        if (limit + 1 >= congestedLimit && clock.instant().isBefore(nextProbe)) return
        if (limit >= congestedLimit) {
            congestedLimit = Int.MAX_VALUE
            backoff = probeBackoff
        }
        update(
            inFlight,
            limit + 1,
            "responses stayed at ${times}× the unloaded time while requests waited",
        )
    }

    private fun Output.decreaseTo(requests: Int, because: String) {
        if (limit == 1) return
        val lowered = requests.coerceIn(1, limit - 1)
        if (congestedLimit == limit) backoff = backoff.next()
        congestedLimit = limit
        nextProbe = clock.instant().plus(backoff.wait)
        update(inFlight, lowered, because)
        round.clear()
        limitedInRound = 0
    }

    private class Baseline {
        private val recent = ArrayDeque<Duration>()

        val fastest: Duration?
            get() = recent.minOrNull()

        fun record(roundTrip: Duration) {
            recent += roundTrip
            if (recent.size > BASELINE_SAMPLES) recent.removeFirst()
        }
    }

    companion object {
        const val INITIAL_REQUESTS_IN_FLIGHT = 1
        const val MAX_REQUESTS_IN_FLIGHT = 8
        val PROBE_BACKOFF = Backoff(Duration.ofMinutes(1), Duration.ofMinutes(30))
        private const val MIN_ROUND_SAMPLES = 8
        private const val BASELINE_SAMPLES = 16
        private const val UNCONGESTED = 1.3
        private const val CONGESTED = 1.8
    }
}
