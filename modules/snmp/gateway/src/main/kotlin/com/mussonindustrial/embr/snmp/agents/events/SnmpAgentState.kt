package com.mussonindustrial.embr.snmp.agents.events

class SnmpAgentState<T>(val key: SnmpAgentStateKey, initial: T) {

    @Volatile
    var value: T = initial
        internal set
}
