package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.model.BasicOidValue
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.model.toOid
import com.mussonindustrial.embr.snmp.opc.SnmpErrorStatus
import com.mussonindustrial.embr.snmp.opc.types.SnmpDataType
import org.eclipse.milo.opcua.stack.core.StatusCodes
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant
import org.snmp4j.smi.Variable
import org.snmp4j.smi.VariableBinding

sealed interface SnmpResult {

    fun toDataValue(): DataValue

    data class Value(val variable: Variable) : SnmpResult {
        override fun toDataValue(): DataValue {
            if (variable.isException) return DataValue(StatusCodes.Bad_NotFound)
            val dataType =
                SnmpDataType.of(variable) ?: return DataValue(Variant.ofString(variable.toString()))
            return DataValue(dataType.toVariant(variable))
        }
    }

    data class AgentError(val errorStatus: Int) : SnmpResult {
        override fun toDataValue() = DataValue(SnmpErrorStatus.toStatusCode(errorStatus))
    }

    data object NoResponse : SnmpResult {
        override fun toDataValue() = DataValue(StatusCodes.Bad_CommunicationError)
    }
}

fun VariableBinding.toOidResult(): OidValue<SnmpResult> =
    BasicOidValue(oid.toOid(), SnmpResult.Value(variable))
