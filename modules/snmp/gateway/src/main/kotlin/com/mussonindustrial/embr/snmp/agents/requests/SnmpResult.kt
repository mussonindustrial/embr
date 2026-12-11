package com.mussonindustrial.embr.snmp.agents.requests

import org.eclipse.milo.opcua.stack.core.StatusCodes
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue

sealed interface SnmpResult {

    fun toDataValue(): DataValue

    data class Value(val value: SnmpValue, val encodedSize: Int) : SnmpResult {
        override fun toDataValue(): DataValue = DataValue(value.toVariant())
    }

    data object NotFound : SnmpResult {
        override fun toDataValue() = DataValue(StatusCodes.Bad_NotFound)
    }

    data class AgentError(val error: SnmpError) : SnmpResult {
        override fun toDataValue() = DataValue(error.statusCode)
    }

    data object NoResponse : SnmpResult {
        override fun toDataValue() = DataValue(StatusCodes.Bad_CommunicationError)
    }
}
