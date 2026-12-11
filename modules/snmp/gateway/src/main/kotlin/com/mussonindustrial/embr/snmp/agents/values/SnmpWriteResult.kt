package com.mussonindustrial.embr.snmp.agents.values

sealed interface SnmpWriteResult {

    data object Written : SnmpWriteResult

    data class Rejected(val error: SnmpError) : SnmpWriteResult

    data object NoResponse : SnmpWriteResult

    data object NoWriteCommunity : SnmpWriteResult

    data class InvalidValue(val dataType: SnmpDataType) : SnmpWriteResult
}
