package com.mussonindustrial.embr.snmp.agents.events

enum class SnmpAgentStateKey(val displayName: String, val log: LogPolicy) {
    MAX_REQUEST_SIZE("Max request size", LogPolicy.ALWAYS),
    MAX_RESPONSE_SIZE("Max response size", LogPolicy.ALWAYS),
    MAX_BINDINGS("Max bindings per request", LogPolicy.ALWAYS),
    GETBULK("GETBULK support", LogPolicy.ALWAYS),
    MAX_REPETITIONS("Max GETBULK repetitions", LogPolicy.ALWAYS),
    QUARANTINE("Quarantine", LogPolicy.COLLAPSE_REPEATS),
    CONNECTION("Connection", LogPolicy.ALWAYS),
    REQUESTS_IN_FLIGHT("Requests in flight", LogPolicy.COLLAPSE_REPEATS),
    DATA_TYPES("Data types", LogPolicy.NEVER);

    enum class LogPolicy {
        ALWAYS,
        COLLAPSE_REPEATS,
        NEVER,
    }
}
