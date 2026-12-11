package com.mussonindustrial.embr.snmp.agents.connection

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ReconnectAttempted
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ReconnectProbeAnswered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ReconnectProbeUnanswered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ReconnectWaitStarted
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEventBus
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEventHandler
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentHandlers.Companion.handlers
import com.mussonindustrial.embr.snmp.agents.transport.SnmpAgentSession
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.util.completed
import com.mussonindustrial.embr.snmp.util.toSnmp4j
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import org.snmp4j.PDU
import org.snmp4j.smi.VariableBinding

class SnmpAgentReconnectProbe(
    private val session: SnmpAgentSession,
    private val executor: ScheduledExecutorService,
    private val connection: SnmpAgentConnection,
    private val events: SnmpAgentEventBus,
    private val probe: Oid,
    logger: LoggerEx,
) : SnmpAgentEventHandler {
    private val logger = logger.createSubLogger(SnmpAgentReconnectProbe::class.java)
    private var isScheduled = false

    override val handlers =
        handlers(this) {
            on<ReconnectWaitStarted> { scheduleWhenDue() }
        }

    @Synchronized
    private fun scheduleWhenDue() {
        val delay = connection.timeUntilReconnect() ?: return
        if (isScheduled) return
        isScheduled = true
        executor.schedule(::attempt, delay.toMillis(), TimeUnit.MILLISECONDS)
    }

    private fun attempt() {
        synchronized(this) { isScheduled = false }
        events.publish(ReconnectAttempted)
        if (connection.state != SnmpAgentConnection.State.RECONNECTING) return scheduleWhenDue()
        send().whenComplete { response, _ ->
            if (response == null) logger.debug("No answer to a reconnect attempt.")
            events.publish(
                if (response != null) ReconnectProbeAnswered else ReconnectProbeUnanswered,
            )
        }
    }

    private fun send(): CompletableFuture<PDU?> {
        val request =
            session.createPdu(session.readTarget, PDU.GET).apply {
                add(VariableBinding(probe.toSnmp4j()))
            }
        return try {
            session.send(request, session.readTarget)
        } catch (_: RuntimeException) {
            completed(null)
        }
    }
}
