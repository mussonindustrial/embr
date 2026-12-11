package com.mussonindustrial.embr.snmp.testing

import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentAdaptation
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.RequestCompleted
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEventHandler
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentHandlers
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestOutcome
import java.time.Duration
import org.snmp4j.PDU
import org.snmp4j.smi.OID
import org.snmp4j.smi.VariableBinding

class Handled(val changes: List<SnmpAgentAdaptation>, val published: List<SnmpAgentEvent>)

fun SnmpAgentEventHandler.handle(vararg events: SnmpAgentEvent): Handled {
    val output = SnmpAgentHandlers.Output()
    events.forEach { handlers.handle(it, output) }
    return Handled(output.changes.toList(), output.published.toList())
}

fun responseWith(bindings: Int): PDU =
    PDU().apply {
        type = PDU.RESPONSE
        repeat(bindings) { add(VariableBinding(OID("1.3.6.1.4.1.99.$it.0"))) }
    }

fun requestCompleted(
    outcome: RequestOutcome,
    roundTrip: Duration = Duration.ofMillis(10),
    isTentative: Boolean = false,
    overlapped: Boolean = false,
    othersWaiting: Boolean = false,
    type: Int = PDU.GET,
) = RequestCompleted(type, outcome, roundTrip, isTentative, overlapped, othersWaiting)
