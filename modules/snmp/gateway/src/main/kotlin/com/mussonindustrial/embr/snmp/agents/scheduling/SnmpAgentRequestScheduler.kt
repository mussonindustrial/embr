package com.mussonindustrial.embr.snmp.agents.scheduling

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentSession
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.PriorityQueue
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import org.snmp4j.PDU
import org.snmp4j.Target
import org.snmp4j.smi.Address

class SnmpAgentRequestScheduler(
    private val session: SnmpAgentSession,
    val executor: ScheduledExecutorService,
    private val clock: Clock,
    logger: LoggerEx,
    private val limits: Limits = Limits(),
) {
    val connection = SnmpAgentConnection(clock)

    private val logger = logger.createSubLogger(SnmpAgentRequestScheduler::class.java)

    private val lock = Any()
    private val queue = PriorityQueue(compareBy<QueuedRequest>({ it.priority }, { it.sequence }))
    private var nextSequence = 0L
    private var inFlight = 0
    private var nextBackgroundStart = Instant.MIN
    private var isWakeUpScheduled = false

    val queuedCount: Int
        get() = synchronized(lock) { queue.size }

    fun send(
        request: PDU,
        target: Target<Address>,
        priority: RequestPriority,
        mayGoUnanswered: Boolean = false,
    ): CompletableFuture<PDU?> {
        val queued =
            synchronized(lock) {
                QueuedRequest(request, target, priority, mayGoUnanswered, nextSequence++).also {
                    queue.add(it)
                }
            }
        dispatch()
        return queued.response
    }

    private fun dispatch() {
        val started = mutableListOf<QueuedRequest>()
        val rejected = mutableListOf<QueuedRequest>()
        synchronized(lock) {
            while (inFlight < limits.maxInFlight) {
                val next = queue.peek() ?: break
                if (next.priority == RequestPriority.BACKGROUND && !isBackgroundAllowed()) {
                    scheduleBackgroundWakeUp()
                    break
                }
                queue.poll()
                next.admission = connection.admit(next.mayAttemptReconnect)
                if (next.admission == SnmpAgentConnection.Admission.REJECTED) {
                    rejected += next
                } else {
                    inFlight++
                    started += next
                }
            }
        }
        rejected.forEach { it.response.completeAsync({ null }, executor) }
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
        sendThroughSession(queued).whenComplete { response, _ ->
            finish(queued, response, Duration.between(sentAt, clock.instant()))
        }
    }

    private fun sendThroughSession(queued: QueuedRequest): CompletableFuture<PDU?> =
        try {
            session.send(queued.request, queued.target)
        } catch (_: RuntimeException) {
            CompletableFuture.completedFuture(null)
        }

    private fun finish(queued: QueuedRequest, response: PDU?, roundTrip: Duration) {
        synchronized(lock) {
            inFlight--
            if (queued.priority == RequestPriority.BACKGROUND) {
                val pause = maxOf(limits.minBackgroundInterval, roundTrip)
                nextBackgroundStart = clock.instant().plus(pause)
            }
        }
        when {
            response != null -> connection.recordResponse()
            queued.mayGoUnanswered -> logUnanswered(queued)
            else -> {
                logUnanswered(queued)
                connection.recordNoResponse(queued.admission)
            }
        }
        queued.response.completeAsync({ response }, executor)
        dispatch()
    }

    private fun logUnanswered(queued: QueuedRequest) {
        logger.debug(
            "No answer to ${PDU.getTypeString(queued.request.type)} of " +
                "${queued.request.size()} bindings (${queued.request.berLength} bytes) " +
                "sent at ${queued.priority} priority.",
        )
    }

    private class QueuedRequest(
        val request: PDU,
        val target: Target<Address>,
        val priority: RequestPriority,
        val mayGoUnanswered: Boolean,
        val sequence: Long,
    ) {
        val response = CompletableFuture<PDU?>()
        var admission = SnmpAgentConnection.Admission.REJECTED

        val mayAttemptReconnect: Boolean
            get() = priority == RequestPriority.INTERACTIVE && !mayGoUnanswered
    }

    data class Limits(
        val maxInFlight: Int = 2,
        val minBackgroundInterval: Duration = Duration.ofMillis(100),
    )
}
