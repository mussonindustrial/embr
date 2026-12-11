package com.mussonindustrial.embr.snmp.agents.scheduling

import org.snmp4j.PDU

sealed interface RequestOutcome {
    val usableResponse: PDU?
        get() =
            (this as? Answered)?.response?.takeIf { it.errorStatus == PDU.noError && it.size() > 0 }

    data class Answered(val response: PDU) : RequestOutcome

    data class Unanswered(val agentAnsweredMeanwhile: Boolean) : RequestOutcome

    data object NotSent : RequestOutcome
}
