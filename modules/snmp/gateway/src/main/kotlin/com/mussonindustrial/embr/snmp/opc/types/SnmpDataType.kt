package com.mussonindustrial.embr.snmp.opc.types

import com.inductiveautomation.ignition.common.TypeUtilities
import com.mussonindustrial.embr.snmp.agents.requests.SnmpValue
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.opc.SnmpNamespace
import org.eclipse.milo.opcua.stack.core.NodeIds
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned.uint
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned.ulong

enum class SnmpDataType(
    val displayName: String,
    val nodeIdentifier: Int,
    val parentType: NodeId,
    private val variantOf: (SnmpValue) -> Variant,
    private val valueOf: (Any?) -> SnmpValue,
) {
    NULL("Null", 0, NodeIds.BaseDataType, { Variant.NULL_VALUE }, { SnmpValue.Null }),
    INT32(
        "Int32",
        1,
        NodeIds.Int32,
        { Variant((it as SnmpValue.Integer32).value) },
        { SnmpValue.Integer32(TypeUtilities.toInteger(it)) },
    ),
    UINT32(
        "UInt32",
        2,
        NodeIds.UInt32,
        SnmpValue::toUInt32Variant,
        { SnmpValue.Unsigned32(UINT32, TypeUtilities.toLong(it)) },
    ),
    OCTET_STRING(
        "OctetString",
        3,
        NodeIds.String,
        { Variant.ofString((it as SnmpValue.OctetString).text) },
        { SnmpValue.OctetString(TypeUtilities.toString(it).orEmpty().toByteArray()) },
    ),
    OBJECT_IDENTIFIER(
        "Oid",
        4,
        NodeIds.String,
        { Variant.ofString((it as SnmpValue.ObjectIdentifier).value.numeric) },
        { SnmpValue.ObjectIdentifier(Oid.parse(TypeUtilities.toString(it).orEmpty())) },
    ),
    IP_ADDRESS(
        "IpAddress",
        5,
        NodeIds.String,
        { Variant.ofString((it as SnmpValue.IpAddress).address) },
        { SnmpValue.IpAddress(ipv4Address(TypeUtilities.toString(it).orEmpty())) },
    ),
    COUNTER32(
        "Counter32",
        6,
        NodeIds.UInt32,
        SnmpValue::toUInt32Variant,
        { SnmpValue.Unsigned32(COUNTER32, TypeUtilities.toLong(it)) },
    ),
    COUNTER64(
        "Counter64",
        7,
        NodeIds.UInt64,
        { Variant.ofUInt64(ulong((it as SnmpValue.Counter64).value.toLong())) },
        { SnmpValue.Counter64(TypeUtilities.toLong(it).toULong()) },
    ),
    GAUGE32(
        "Gauge32",
        8,
        NodeIds.UInt32,
        SnmpValue::toUInt32Variant,
        { SnmpValue.Unsigned32(GAUGE32, TypeUtilities.toLong(it)) },
    ),
    TIME_TICKS(
        "TimeTicks",
        9,
        NodeIds.UInt32,
        SnmpValue::toUInt32Variant,
        { SnmpValue.Unsigned32(TIME_TICKS, TypeUtilities.toLong(it)) },
    );

    val nodeId: NodeId
        get() = SnmpNamespace.nodeId(nodeIdentifier)

    fun toVariant(value: SnmpValue): Variant = variantOf(value)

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

private fun SnmpValue.toUInt32Variant(): Variant =
    Variant.ofUInt32(uint((this as SnmpValue.Unsigned32).value))

private fun ipv4Address(text: String): String {
    val octets = text.trim().split(".")
    require(octets.size == 4 && octets.all { it.toIntOrNull() in 0..255 }) {
        "'$text' is not an IPv4 address."
    }
    return octets.joinToString(".") { it.toInt().toString() }
}
