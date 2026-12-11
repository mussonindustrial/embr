package com.mussonindustrial.embr.snmp.agents.scheduling

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentSession
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.util.toSnmp4j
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
import org.snmp4j.smi.VariableBinding

class SnmpAgentRequestScheduler(
    private val session: SnmpAgentSession,
    val executor: ScheduledExecutorService,
    private val clock: Clock,
    logger: LoggerEx,
    private val limits: Limits = Limits(),
    private val reconnectProbe: Oid = SYS_OBJECT_ID,
) {
    val connection =
        SnmpAgentConnection(clock, limits.initialReconnectWait, limits.maximumReconnectWait)

    private val logger = logger.createSubLogger(SnmpAgentRequestScheduler::class.java)

    private val lock = Any()
    private val queue = PriorityQueue(compareBy<QueuedRequest>({ it.priority }, { it.sequence }))
    private var nextSequence = 0L
    private var inFlight = 0
    private var nextBackgroundStart = Instant.MIN
    private var isWakeUpScheduled = false
    private var isReconnectScheduled = false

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
                if (connection.isAdmittingRequests) {
                    inFlight++
                    started += next
                } else {
                    rejected += next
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
        sendThroughSession(queued.request, queued.target).whenComplete { response, _ ->
            finish(queued, response, Duration.between(sentAt, clock.instant()))
        }
    }

    private fun sendThroughSession(request: PDU, target: Target<Address>): CompletableFuture<PDU?> =
        try {
            session.send(request, target)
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
                connection.recordNoResponse()
                scheduleReconnect()
            }
        }
        queued.response.completeAsync({ response }, executor)
        dispatch()
    }

    private fun scheduleReconnect() {
        val delay = connection.timeUntilReconnect() ?: return
        synchronized(lock) {
            if (isReconnectScheduled) return
            isReconnectScheduled = true
        }
        executor.schedule(::reconnect, delay.toMillis(), TimeUnit.MILLISECONDS)
    }

    private fun reconnect() {
        synchronized(lock) { isReconnectScheduled = false }
        if (!connection.beginReconnect()) return scheduleReconnect()

        val probe =
            session.createPdu(session.readTarget, PDU.GET).apply {
                add(VariableBinding(reconnectProbe.toSnmp4j()))
            }
        sendThroughSession(probe, session.readTarget).whenComplete { response, _ ->
            if (response != null) {
                connection.recordResponse()
            } else {
                logger.debug("No answer to a reconnect attempt.")
                connection.recordReconnectFailed()
                scheduleReconnect()
            }
            dispatch()
        }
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
    }

    data class Limits(
        val maxInFlight: Int = 2,
        val minBackgroundInterval: Duration = Duration.ofMillis(100),
        val initialReconnectWait: Duration = Duration.ofSeconds(5),
        val maximumReconnectWait: Duration = Duration.ofSeconds(60),
    )

    companion object {
        val SYS_OBJECT_ID: Oid = Oid.parse("1.3.6.1.2.1.1.2.0")
    }
}
