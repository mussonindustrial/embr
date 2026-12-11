package com.mussonindustrial.embr.snmp.agents.scheduling

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentSession
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.util.completed
import com.mussonindustrial.embr.snmp.util.toSnmp4j
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import org.snmp4j.PDU
import org.snmp4j.smi.VariableBinding

internal class ReconnectProbe(
    private val session: SnmpAgentSession,
    private val executor: ScheduledExecutorService,
    private val connection: SnmpAgentConnection,
    private val probe: Oid,
    logger: LoggerEx,
) {
    private val logger = logger.createSubLogger(ReconnectProbe::class.java)
    private var isScheduled = false

    fun scheduleWhenDue() {
        val delay = connection.timeUntilReconnect() ?: return
        synchronized(this) {
            if (isScheduled) return
            isScheduled = true
        }
        executor.schedule(::attempt, delay.toMillis(), TimeUnit.MILLISECONDS)
    }

    private fun attempt() {
        synchronized(this) { isScheduled = false }
        if (!connection.beginReconnect()) return scheduleWhenDue()
        send().whenComplete { response, _ ->
            if (response != null) return@whenComplete connection.recordResponse()
            logger.debug("No answer to a reconnect attempt.")
            connection.recordReconnectFailed()
            scheduleWhenDue()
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
