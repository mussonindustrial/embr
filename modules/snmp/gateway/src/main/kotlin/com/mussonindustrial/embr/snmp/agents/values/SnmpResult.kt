package com.mussonindustrial.embr.snmp.agents.values

sealed interface SnmpResult {

    data class Value(val value: SnmpValue, val encodedSize: Int) : SnmpResult

    data object NotFound : SnmpResult

    data class AgentError(val error: SnmpError) : SnmpResult

    data object NoResponse : SnmpResult
}
