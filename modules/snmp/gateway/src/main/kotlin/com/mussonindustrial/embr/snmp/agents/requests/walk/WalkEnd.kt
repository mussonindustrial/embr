package com.mussonindustrial.embr.snmp.agents.requests.walk

enum class WalkEnd {
    SUBTREE_EXHAUSTED,
    LEAF_LIMIT_REACHED,
    NO_RESPONSE,
    AGENT_ERROR,
    OUT_OF_ORDER,
}
