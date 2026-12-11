package com.mussonindustrial.embr.snmp.agents.scheduling

import com.mussonindustrial.embr.snmp.util.Backoff
import java.time.Clock
import java.time.Duration
import java.time.Instant

internal class ConcurrencyLimit(
    private val clock: Clock,
    initial: Int,
    private val maximum: Int,
    private val probeBackoff: Backoff,
) {
    var limit = initial.coerceIn(1, maximum)
        private set

    private val baselines = mutableMapOf<Int, Baseline>()
    private val round = mutableListOf<Double>()
    private var limitedInRound = 0
    private var congestedLimit = Int.MAX_VALUE
    private var backoff = probeBackoff
    private var nextProbe = Instant.MIN

    fun record(
        queued: QueuedRequest,
        outcome: RequestOutcome,
        roundTrip: Duration,
        othersWaiting: Boolean,
    ) {
        when (outcome) {
            is RequestOutcome.Answered ->
                recordAnswered(
                    Sample(
                        kindOf(queued.request.type, outcome.response.size()),
                        roundTrip,
                        ranAlone = !queued.overlapped,
                        othersWaiting,
                    ),
                )
            is RequestOutcome.Unanswered -> if (queued.overlapped) recordDropped()
            RequestOutcome.NotSent -> {}
        }
    }

    fun recordAnswered(sample: Sample) {
        val baseline = baselines.getOrPut(sample.kind) { Baseline() }
        if (sample.ranAlone) baseline.record(sample.roundTrip)
        val unloaded = baseline.fastest ?: return
        round += sample.roundTrip.toNanos().toDouble() / unloaded.toNanos().coerceAtLeast(1)
        if (sample.othersWaiting) limitedInRound++
        if (round.size >= maxOf(MIN_ROUND_SAMPLES, 2 * limit)) endRound()
    }

    fun recordDropped() {
        decreaseTo(limit / 2)
    }

    private fun endRound() {
        val queueing = round.sorted()[round.size / 2]
        val wasLimited = 2 * limitedInRound >= round.size
        round.clear()
        limitedInRound = 0
        when {
            queueing > CONGESTED -> decreaseTo((limit / queueing).toInt())
            queueing < UNCONGESTED && wasLimited -> increase()
        }
    }

    private fun increase() {
        if (limit >= maximum) return
        if (limit + 1 >= congestedLimit && clock.instant().isBefore(nextProbe)) return
        if (limit >= congestedLimit) {
            congestedLimit = Int.MAX_VALUE
            backoff = probeBackoff
        }
        limit++
    }

    private fun decreaseTo(requests: Int) {
        if (limit == 1) return
        val lowered = requests.coerceIn(1, limit - 1)
        if (congestedLimit == limit) backoff = backoff.next()
        congestedLimit = limit
        nextProbe = clock.instant().plus(backoff.wait)
        limit = lowered
        round.clear()
        limitedInRound = 0
    }

    data class Sample(
        val kind: Int,
        val roundTrip: Duration,
        val ranAlone: Boolean,
        val othersWaiting: Boolean,
    )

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
        fun kindOf(pduType: Int, responseBindings: Int): Int =
            pduType * Int.SIZE_BITS + Int.SIZE_BITS - responseBindings.countLeadingZeroBits()

        private const val MIN_ROUND_SAMPLES = 8
        private const val BASELINE_SAMPLES = 16
        private const val UNCONGESTED = 1.3
        private const val CONGESTED = 1.8
    }
}
