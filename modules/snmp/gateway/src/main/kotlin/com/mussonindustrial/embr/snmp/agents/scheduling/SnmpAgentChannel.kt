package com.mussonindustrial.embr.snmp.agents.scheduling

import com.mussonindustrial.embr.snmp.agents.transport.SnmpAgentSession
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.util.toSnmp4j
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.Target
import org.snmp4j.smi.Address
import org.snmp4j.smi.VariableBinding

class SnmpAgentChannel(
    private val session: SnmpAgentSession,
    private val scheduler: SnmpAgentRequestScheduler,
) {
    val readTarget: Target<Address>
        get() = session.readTarget

    val writeTarget: Target<Address>?
        get() = session.writeTarget

    fun createReadPdu(type: Int, oids: List<Oid> = emptyList(), maxRepetitions: Int = 1): PDU =
        session.createPdu(session.readTarget, type).apply {
            oids.forEach { add(VariableBinding(it.toSnmp4j())) }
            if (type == PDU.GETBULK) this.maxRepetitions = maxRepetitions
        }

    fun createSetPdu(target: Target<Address>): PDU = session.createPdu(target, PDU.SET)

    fun send(
        request: PDU,
        target: Target<Address>,
        priority: RequestPriority,
        isTentative: Boolean = false,
    ): CompletableFuture<RequestOutcome> =
        scheduler.send(request, target, RequestUrgency(priority), isTentative)

    fun send(
        request: PDU,
        target: Target<Address>,
        urgency: RequestUrgency,
        isTentative: Boolean,
        isMergeable: Boolean = false,
    ): CompletableFuture<RequestOutcome> =
        scheduler.send(request, target, urgency, isTentative, isMergeable)

    fun probe(request: PDU): CompletableFuture<RequestOutcome> =
        send(
            request,
            readTarget.duplicate().apply { retries = 0 },
            RequestPriority.DISCOVERY,
            isTentative = true,
        )
}
