package com.mussonindustrial.embr.snmp.agents.scheduling

import org.snmp4j.PDU

interface RequestMergePolicy {
    fun allows(requests: List<PDU>): Boolean
}
