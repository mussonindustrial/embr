package com.mussonindustrial.embr.snmp.agents.requests.walk

import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import org.snmp4j.smi.OID

data class WalkRequest(
    val root: OID,
    val priority: RequestPriority,
    val startAfter: OID = root,
    val leafLimit: Int = Int.MAX_VALUE,
)
