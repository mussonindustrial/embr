package com.mussonindustrial.embr.snmp.agents.requests.walk

enum class TraversalEnd(val isFailure: Boolean) {
    EXHAUSTED(false),
    LIMIT_REACHED(false),
    NO_RESPONSE(true),
    AGENT_ERROR(true),
    OUT_OF_ORDER(true),
}
