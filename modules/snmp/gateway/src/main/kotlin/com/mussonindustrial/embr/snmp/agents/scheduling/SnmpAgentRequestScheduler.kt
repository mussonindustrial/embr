package com.mussonindustrial.embr.snmp.agents.scheduling

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.agents.connection.SnmpAgentConnection
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.AgentReconnected
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.RequestCompleted
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEventBus
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEventHandler
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentHandlers.Companion.handlers
import com.mussonindustrial.embr.snmp.agents.flow.SnmpAgentConcurrency
import com.mussonindustrial.embr.snmp.agents.transport.SnmpAgentSession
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
    private val events: SnmpAgentEventBus,
    val connection: SnmpAgentConnection,
    private val concurrency: SnmpAgentConcurrency,
    private val mergePolicy: RequestMergePolicy?,
    private val minBackgroundInterval: Duration = MIN_BACKGROUND_INTERVAL,
) : SnmpAgentEventHandler {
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
    private val merged = AtomicLong()

    val mergedRequests: Long
        get() = merged.get()

    private var nextBackgroundStart = Instant.MIN
    private var isWakeUpScheduled = false

    override val handlers =
        handlers(this) {
            on<AgentReconnected> { dispatch() }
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
        val completed =
            synchronized(lock) {
                inFlight--
                active -= queued
                if (queued.urgency.priority == RequestPriority.BACKGROUND) {
                    nextBackgroundStart =
                        clock.instant().plus(maxOf(minBackgroundInterval, roundTrip))
                }
                RequestCompleted(
                    queued.request.type,
                    outcome,
                    roundTrip,
                    queued.isTentative,
                    queued.overlapped,
                    isRequestWaiting(),
                )
            }
        events.publish(completed)
        synchronized(lock) {
            if (retriesAlone) requeueAlone(queued)
            if (queued.isMerged && parts == null) requeueSeparately(queued)
        }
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
        if (outcome is RequestOutcome.Unanswered) logUnanswered(queued)
        queued.outcome.completeAsync({ outcome }, executor)
    }

    private fun completeMerged(
        merge: QueuedRequest,
        outcome: RequestOutcome,
        parts: List<Pair<QueuedRequest, PDU>>?,
    ) {
        if (parts == null) return
        merged.addAndGet(merge.members.size - 1L)
        parts.forEach { (member, response) ->
            member.outcome.completeAsync({ RequestOutcome.Answered(response) }, executor)
        }
    }

    private fun isRequestWaiting(): Boolean =
        queue.peek()?.let { it.urgency.priority != RequestPriority.BACKGROUND } == true

    private fun logUnanswered(queued: QueuedRequest) {
        logger.debug(
            "No answer to ${PDU.getTypeString(queued.request.type)} of " +
                "${queued.request.size()} bindings (${queued.request.berLength} bytes) " +
                "sent at ${queued.urgency.priority} priority.",
        )
    }

    companion object {
        val MIN_BACKGROUND_INTERVAL: Duration = Duration.ofMillis(100)
    }
}
