package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import org.snmp4j.smi.OID
import org.snmp4j.smi.VariableBinding

data class WalkRequest(
    val root: OID,
    val priority: RequestPriority,
    val startAfter: OID = root,
    val leafLimit: Int = Int.MAX_VALUE,
)

data class WalkResult(val leaves: List<VariableBinding>, val end: WalkEnd) {
    val isSubtreeExhausted: Boolean
        get() = end == WalkEnd.SubtreeExhausted
}

enum class WalkEnd {
    SubtreeExhausted,
    LeafLimitReached,
    NoResponse,
    AgentError,
    OutOfOrder,
}
