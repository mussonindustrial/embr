package com.mussonindustrial.embr.snmp.util

import com.mussonindustrial.embr.snmp.agents.requests.SnmpResult
import com.mussonindustrial.embr.snmp.agents.requests.SnmpValue
import com.mussonindustrial.embr.snmp.model.BasicOidValue
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.opc.types.SnmpDataType
import org.snmp4j.smi.Counter32
import org.snmp4j.smi.Counter64
import org.snmp4j.smi.Gauge32
import org.snmp4j.smi.Integer32
import org.snmp4j.smi.IpAddress
import org.snmp4j.smi.Null
import org.snmp4j.smi.OID
import org.snmp4j.smi.OctetString
import org.snmp4j.smi.TimeTicks
import org.snmp4j.smi.UnsignedInteger32
import org.snmp4j.smi.Variable
import org.snmp4j.smi.VariableBinding

fun VariableBinding.toOidResult(): OidValue<SnmpResult> =
    BasicOidValue(oid.toOid(), variable.toResult())

fun Variable.toResult(): SnmpResult =
    if (isException) SnmpResult.NotFound else SnmpResult.Value(toSnmpValue(), berLength)

fun Variable.toSnmpValue(): SnmpValue =
    when (this) {
        is Integer32 -> SnmpValue.Integer32(value)
        is Counter32 -> SnmpValue.Unsigned32(SnmpDataType.COUNTER32, value)
        is Gauge32 -> SnmpValue.Unsigned32(SnmpDataType.GAUGE32, value)
        is TimeTicks -> SnmpValue.Unsigned32(SnmpDataType.TIME_TICKS, value)
        is UnsignedInteger32 -> SnmpValue.Unsigned32(SnmpDataType.UINT32, value)
        is Counter64 -> SnmpValue.Counter64(value.toULong())
        is IpAddress -> SnmpValue.IpAddress(toString())
        is OctetString -> SnmpValue.OctetString(value)
        is OID -> SnmpValue.ObjectIdentifier(toOid())
        is Null -> SnmpValue.Null
        else -> SnmpValue.OctetString(toString().toByteArray())
    }

fun SnmpValue.toVariable(): Variable =
    when (this) {
        is SnmpValue.Integer32 -> Integer32(value)
        is SnmpValue.Unsigned32 -> unsigned32Variable(dataType, value)
        is SnmpValue.Counter64 -> Counter64(value.toLong())
        is SnmpValue.OctetString -> OctetString(toByteArray())
        is SnmpValue.ObjectIdentifier -> value.toSnmp4j()
        is SnmpValue.IpAddress -> IpAddress(address)
        SnmpValue.Null -> Null()
    }

private fun unsigned32Variable(dataType: SnmpDataType, value: Long): Variable =
    when (dataType) {
        SnmpDataType.COUNTER32 -> Counter32(value)
        SnmpDataType.GAUGE32 -> Gauge32(value)
        SnmpDataType.TIME_TICKS -> TimeTicks(value)
        else -> UnsignedInteger32(value)
    }
