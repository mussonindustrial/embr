package com.mussonindustrial.embr.snmp.agents.scheduling

import java.time.Instant

data class RequestUrgency(val priority: RequestPriority, val deadline: Instant? = null) {

    companion object {
        val INTERACTIVE = RequestUrgency(RequestPriority.INTERACTIVE)
        val BACKGROUND = RequestUrgency(RequestPriority.BACKGROUND)
    }
}
