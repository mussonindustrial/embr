package com.mussonindustrial.embr.snmp.agents.requests

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.scheduling.AgentRequestScheduler
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.agents.session.AgentSession
import com.mussonindustrial.embr.snmp.model.ObjectModel
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.Target
import org.snmp4j.smi.Address

class AgentChannel(
    val session: AgentSession,
    val scheduler: AgentRequestScheduler,
    val profile: SnmpAgentProfile,
    val model: ObjectModel,
    val logger: LoggerEx,
) {
    val readTarget: Target<Address>
        get() = session.readTarget

    fun createReadPdu(type: Int): PDU = session.createPdu(session.readTarget, type)

    fun send(
        request: PDU,
        target: Target<Address>,
        priority: RequestPriority,
        mayGoUnanswered: Boolean = false,
    ): CompletableFuture<PDU?> = scheduler.send(request, target, priority, mayGoUnanswered)
}
