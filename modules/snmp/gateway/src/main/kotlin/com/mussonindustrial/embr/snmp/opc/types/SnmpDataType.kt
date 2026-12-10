package com.mussonindustrial.embr.snmp.opc.types

import com.inductiveautomation.ignition.common.TypeUtilities
import com.mussonindustrial.embr.snmp.opc.SnmpNamespace
import org.eclipse.milo.opcua.stack.core.NodeIds
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned.uint
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned.ulong
import org.snmp4j.smi.Counter32 as SmiCounter32
import org.snmp4j.smi.Counter64 as SmiCounter64
import org.snmp4j.smi.Gauge32 as SmiGauge32
import org.snmp4j.smi.Integer32
import org.snmp4j.smi.IpAddress as SmiIpAddress
import org.snmp4j.smi.Null as SmiNull
import org.snmp4j.smi.OID
import org.snmp4j.smi.OctetString as SmiOctetString
import org.snmp4j.smi.TimeTicks as SmiTimeTicks
import org.snmp4j.smi.UnsignedInteger32
import org.snmp4j.smi.Variable

enum class SnmpDataType(
    val displayName: String,
    val nodeIdentifier: Int,
    val parentType: NodeId,
    val variableClass: Class<out Variable>,
    private val variantOf: (Variable) -> Variant,
    private val variableOf: (Any?) -> Variable,
) {
    NULL(
        "Null",
        0,
        NodeIds.BaseDataType,
        SmiNull::class.java,
        { Variant.NULL_VALUE },
        { SmiNull() },
    ),
    INT32(
        "Int32",
        1,
        NodeIds.Int32,
        Integer32::class.java,
        { Variant(it.toInt()) },
        { Integer32(TypeUtilities.toInteger(it)) },
    ),
    UINT32(
        "UInt32",
        2,
        NodeIds.UInt32,
        UnsignedInteger32::class.java,
        Variable::toUInt32Variant,
        { UnsignedInteger32(TypeUtilities.toLong(it)) },
    ),
    OCTET_STRING(
        "OctetString",
        3,
        NodeIds.String,
        SmiOctetString::class.java,
        Variable::toStringVariant,
        { SmiOctetString(TypeUtilities.toString(it)) },
    ),
    OBJECT_IDENTIFIER(
        "Oid",
        4,
        NodeIds.String,
        OID::class.java,
        Variable::toStringVariant,
        { OID(TypeUtilities.toString(it)) },
    ),
    IP_ADDRESS(
        "IpAddress",
        5,
        NodeIds.String,
        SmiIpAddress::class.java,
        Variable::toStringVariant,
        { SmiIpAddress(TypeUtilities.toString(it)) },
    ),
    COUNTER32(
        "Counter32",
        6,
        NodeIds.UInt32,
        SmiCounter32::class.java,
        Variable::toUInt32Variant,
        { SmiCounter32(TypeUtilities.toLong(it)) },
    ),
    COUNTER64(
        "Counter64",
        7,
        NodeIds.UInt64,
        SmiCounter64::class.java,
        { Variant.ofUInt64(ulong(it.toLong())) },
        { SmiCounter64(TypeUtilities.toLong(it)) },
    ),
    GAUGE32(
        "Gauge32",
        8,
        NodeIds.UInt32,
        SmiGauge32::class.java,
        Variable::toUInt32Variant,
        { SmiGauge32(TypeUtilities.toLong(it)) },
    ),
    TIME_TICKS(
        "TimeTicks",
        9,
        NodeIds.UInt32,
        SmiTimeTicks::class.java,
        Variable::toUInt32Variant,
        { SmiTimeTicks(TypeUtilities.toLong(it)) },
    );

    val nodeId: NodeId
        get() = SnmpNamespace.nodeId(nodeIdentifier)

    fun toVariant(variable: Variable): Variant = variantOf(variable)

    fun toVariable(value: Any?): Variable = variableOf(value)

    companion object {
        private val byVariableClass = entries.associateBy { it.variableClass }

        fun of(variable: Variable): SnmpDataType? =
            byVariableClass[variable.javaClass]
                ?: entries.firstOrNull { it.variableClass.isInstance(variable) }

        fun inferFrom(value: Any?): SnmpDataType =
            when (value) {
                is Int,
                is Short,
                is Byte -> INT32
                else -> OCTET_STRING
            }
    }
}

private fun Variable.toUInt32Variant(): Variant = Variant.ofUInt32(uint(toLong()))

private fun Variable.toStringVariant(): Variant = Variant.ofString(toString())
