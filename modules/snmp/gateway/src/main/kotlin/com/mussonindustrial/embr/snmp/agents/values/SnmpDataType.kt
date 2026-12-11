package com.mussonindustrial.embr.snmp.agents.values

import com.inductiveautomation.ignition.common.TypeUtilities
import com.mussonindustrial.embr.snmp.model.Oid

enum class SnmpDataType(
    val displayName: String,
    private val valueOf: (Any?) -> SnmpValue,
) {
    NULL("Null", { SnmpValue.Null }),
    INT32(
        "Int32",
        { SnmpValue.Integer32(TypeUtilities.toInteger(it)) },
    ),
    UINT32(
        "UInt32",
        { SnmpValue.Unsigned32(UINT32, TypeUtilities.toLong(it)) },
    ),
    OCTET_STRING(
        "OctetString",
        { SnmpValue.OctetString(TypeUtilities.toString(it).orEmpty().toByteArray()) },
    ),
    OBJECT_IDENTIFIER(
        "Oid",
        { SnmpValue.ObjectIdentifier(Oid.parse(TypeUtilities.toString(it).orEmpty())) },
    ),
    IP_ADDRESS(
        "IpAddress",
        { SnmpValue.IpAddress(ipv4Address(TypeUtilities.toString(it).orEmpty())) },
    ),
    COUNTER32(
        "Counter32",
        { SnmpValue.Unsigned32(COUNTER32, TypeUtilities.toLong(it)) },
    ),
    COUNTER64(
        "Counter64",
        { SnmpValue.Counter64(TypeUtilities.toLong(it).toULong()) },
    ),
    GAUGE32(
        "Gauge32",
        { SnmpValue.Unsigned32(GAUGE32, TypeUtilities.toLong(it)) },
    ),
    TIME_TICKS(
        "TimeTicks",
        { SnmpValue.Unsigned32(TIME_TICKS, TypeUtilities.toLong(it)) },
    );

    fun valueOf(raw: Any?): SnmpValue = valueOf.invoke(raw)

    companion object {
        fun inferFrom(value: Any?): SnmpDataType =
            when (value) {
                is Int,
                is Short,
                is Byte -> INT32
                else -> OCTET_STRING
            }
    }
}

private fun ipv4Address(text: String): String {
    val octets = text.trim().split(".")
    require(octets.size == 4 && octets.all { it.toIntOrNull() in 0..255 }) {
        "'$text' is not an IPv4 address."
    }
    return octets.joinToString(".") { it.toInt().toString() }
}
