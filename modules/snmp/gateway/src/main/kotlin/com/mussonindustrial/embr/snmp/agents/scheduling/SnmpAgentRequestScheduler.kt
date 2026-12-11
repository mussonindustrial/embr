package com.mussonindustrial.embr.snmp.agents.scheduling

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentSession
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.WellKnownOids
import com.mussonindustrial.embr.snmp.util.Backoff
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.PriorityQueue
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import org.snmp4j.PDU
import org.snmp4j.Target
import org.snmp4j.smi.Address

class SnmpAgentRequestScheduler(
    private val session: SnmpAgentSession,
    val executor: ScheduledExecutorService,
    val clock: Clock,
    logger: LoggerEx,
    private val limits: Limits = Limits(),
    reconnectProbe: Oid = WellKnownOids.SYS_OBJECT_ID,
) {
    val connection = SnmpAgentConnection(clock, limits.reconnectBackoff)

    private val reconnectProbe =
        ReconnectProbe(session, executor, connection, reconnectProbe, logger)

    val load = SnmpAgentLoad(clock)

    private val logger = logger.createSubLogger(SnmpAgentRequestScheduler::class.java)

    private val lock = Any()
    private val queue =
        PriorityQueue(
            compareBy<QueuedRequest>(
                { it.urgency.priority },
                { it.urgency.deadline ?: Instant.MAX },
                { it.sequence },
            ),
        )
    private var nextSequence = 0L
    private var inFlight = 0
    private val active = mutableSetOf<QueuedRequest>()
    private val concurrency =
        ConcurrencyLimit(
            clock,
            limits.initialInFlight,
            limits.maxInFlight,
            limits.concurrencyProbeBackoff,
        )
    private val merged = AtomicLong()

    @Volatile var mergePolicy: RequestMergePolicy? = null

    val mergedRequests: Long
        get() = merged.get()

    private var nextBackgroundStart = Instant.MIN
    private var isWakeUpScheduled = false

    init {
        connection.addReconnectListener(DispatchOnReconnect())
    }

    val queuedCount: Int
        get() = synchronized(lock) { queue.size }

    val maxInFlight: Int
        get() = synchronized(lock) { concurrency.limit }

    fun send(
        request: PDU,
        target: Target<Address>,
        urgency: RequestUrgency,
        isTentative: Boolean = false,
        isMergeable: Boolean = false,
    ): CompletableFuture<RequestOutcome> {
        val queued =
            synchronized(lock) {
                QueuedRequest(request, target, urgency, isTentative, nextSequence++, isMergeable)
                    .also { queue.add(it) }
            }
        dispatch()
        return queued.outcome
    }

    private fun dispatch() {
        val started = mutableListOf<QueuedRequest>()
        val rejected = mutableListOf<QueuedRequest>()
        synchronized(lock) {
            while (inFlight < concurrency.limit && active.none { it.isAlone }) {
                val next = queue.peek() ?: break
                if (next.urgency.priority == RequestPriority.BACKGROUND && !isBackgroundAllowed()) {
                    scheduleBackgroundWakeUp()
                    break
                }
                if (next.isAlone && inFlight > 0) break
                queue.poll()
                if (connection.isAdmittingRequests) {
                    val request = mergePolicy?.let { RequestMerge.absorb(next, queue, it) } ?: next
                    inFlight++
                    active += request
                    if (active.size > 1) active.forEach { it.overlapped = true }
                    started += request
                } else {
                    rejected += next
                }
            }
        }
        rejected.forEach { it.outcome.completeAsync({ RequestOutcome.NotSent }, executor) }
        started.forEach { start(it) }
    }

    private fun isBackgroundAllowed(): Boolean =
        inFlight == 0 && !clock.instant().isBefore(nextBackgroundStart)

    private fun scheduleBackgroundWakeUp() {
        if (inFlight > 0 || isWakeUpScheduled) return
        isWakeUpScheduled = true
        val delay = Duration.between(clock.instant(), nextBackgroundStart).toMillis()
        executor.schedule(::wakeUp, delay.coerceAtLeast(0), TimeUnit.MILLISECONDS)
    }

    private fun wakeUp() {
        synchronized(lock) { isWakeUpScheduled = false }
        dispatch()
    }

    private fun start(queued: QueuedRequest) {
        val sentAt = clock.instant()
        val answeredBefore = connection.answeredRequests
        val sending =
            try {
                session.send(queued.request, queued.target)
            } catch (e: RuntimeException) {
                logger.warn("Failed to send a request to the agent.", e)
                return finish(queued, RequestOutcome.NotSent, Duration.ZERO)
            }
        sending.whenComplete { response, _ ->
            val outcome =
                if (response != null) RequestOutcome.Answered(response)
                else
                    RequestOutcome.Unanswered(
                        queued.isAlone || connection.answeredRequests > answeredBefore,
                    )
            finish(queued, outcome, Duration.between(sentAt, clock.instant()))
        }
    }

    private fun finish(queued: QueuedRequest, outcome: RequestOutcome, roundTrip: Duration) {
        val parts =
            (outcome as? RequestOutcome.Answered)
                ?.takeIf { queued.isMerged }
                ?.let { RequestMerge.split(queued, it.response) }
        val retriesAlone =
            !queued.isMerged &&
                outcome is RequestOutcome.Unanswered &&
                outcome.agentAnsweredMeanwhile &&
                queued.overlapped &&
                !queued.isAlone
        synchronized(lock) {
            inFlight--
            active -= queued
            concurrency.record(queued, outcome, roundTrip, isRequestWaiting())
            if (queued.urgency.priority == RequestPriority.BACKGROUND) {
                nextBackgroundStart =
                    clock.instant().plus(maxOf(limits.minBackgroundInterval, roundTrip))
            }
            if (retriesAlone) requeueAlone(queued)
            if (queued.isMerged && parts == null) requeueSeparately(queued)
        }
        load.recordRequest(outcome, roundTrip)
        when {
            queued.isMerged -> completeMerged(queued, outcome, parts)
            retriesAlone -> logger.debug("Retrying an unanswered request alone.")
            else -> complete(queued, outcome)
        }
        dispatch()
    }

    private fun requeueAlone(queued: QueuedRequest) {
        queued.isAlone = true
        queued.overlapped = false
        queue.add(queued)
    }

    private fun requeueSeparately(merge: QueuedRequest) =
        merge.members.forEach {
            it.isMergeable = false
            queue.add(it)
        }

    private fun complete(queued: QueuedRequest, outcome: RequestOutcome) {
        when (outcome) {
            is RequestOutcome.Answered -> connection.recordResponse()
            is RequestOutcome.Unanswered -> recordUnanswered(queued, outcome)
            RequestOutcome.NotSent -> {}
        }
        queued.outcome.completeAsync({ outcome }, executor)
    }

    private fun completeMerged(
        merge: QueuedRequest,
        outcome: RequestOutcome,
        parts: List<Pair<QueuedRequest, PDU>>?,
    ) {
        if (outcome is RequestOutcome.Answered) connection.recordResponse()
        if (parts == null) return
        merged.addAndGet(merge.members.size - 1L)
        parts.forEach { (member, response) ->
            member.outcome.completeAsync({ RequestOutcome.Answered(response) }, executor)
        }
    }

    private fun isRequestWaiting(): Boolean =
        queue.peek()?.let { it.urgency.priority != RequestPriority.BACKGROUND } == true

    private fun recordUnanswered(queued: QueuedRequest, outcome: RequestOutcome.Unanswered) {
        logUnanswered(queued)
        if (queued.isTentative || outcome.agentAnsweredMeanwhile) return
        connection.recordNoResponse()
        reconnectProbe.scheduleWhenDue()
    }

    private fun logUnanswered(queued: QueuedRequest) {
        logger.debug(
            "No answer to ${PDU.getTypeString(queued.request.type)} of " +
                "${queued.request.size()} bindings (${queued.request.berLength} bytes) " +
                "sent at ${queued.urgency.priority} priority.",
        )
    }

    private inner class DispatchOnReconnect : SnmpAgentConnection.ReconnectListener {
        override fun onReconnected() = dispatch()
    }

    data class Limits(
        val initialInFlight: Int = SnmpAgentProfile.INITIAL_REQUESTS_IN_FLIGHT,
        val maxInFlight: Int = SnmpAgentProfile.MAX_REQUESTS_IN_FLIGHT,
        val concurrencyProbeBackoff: Backoff = SnmpAgentProfile.CONCURRENCY_PROBE_BACKOFF,
        val minBackgroundInterval: Duration = SnmpAgentProfile.MIN_BACKGROUND_INTERVAL,
        val reconnectBackoff: Backoff = SnmpAgentProfile.RECONNECT_BACKOFF,
    )
}
