package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.opc.types.SnmpDataType
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned.uint
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned.ulong

sealed interface SnmpValue {
    val dataType: SnmpDataType

    fun toVariant(): Variant =
        when (this) {
            is Integer32 -> Variant(value)
            is Unsigned32 -> Variant.ofUInt32(uint(value))
            is Counter64 -> Variant.ofUInt64(ulong(value.toLong()))
            is OctetString -> Variant.ofString(text)
            is ObjectIdentifier -> Variant.ofString(value.numeric)
            is IpAddress -> Variant.ofString(address)
            Null -> Variant.NULL_VALUE
        }

    data class Integer32(val value: Int) : SnmpValue {
        override val dataType: SnmpDataType
            get() = SnmpDataType.INT32
    }

    data class Unsigned32(override val dataType: SnmpDataType, val value: Long) : SnmpValue

    data class Counter64(val value: ULong) : SnmpValue {
        override val dataType: SnmpDataType
            get() = SnmpDataType.COUNTER64
    }

    class OctetString(bytes: ByteArray) : SnmpValue {
        private val bytes = bytes.copyOf()

        override val dataType: SnmpDataType
            get() = SnmpDataType.OCTET_STRING

        val size: Int
            get() = bytes.size

        val text: String
            get() =
                if (bytes.all { it.isPrintableAscii() }) String(bytes, Charsets.US_ASCII)
                else bytes.joinToString(":") { "%02x".format(it) }

        fun toByteArray(): ByteArray = bytes.copyOf()

        override fun equals(other: Any?): Boolean =
            other is OctetString && bytes.contentEquals(other.bytes)

        override fun hashCode(): Int = bytes.contentHashCode()

        override fun toString(): String = text

        private fun Byte.isPrintableAscii(): Boolean {
            val char = toInt().toChar()
            return toInt() >= 0 && (!char.isISOControl() || char.isWhitespace())
        }
    }

    data class ObjectIdentifier(val value: Oid) : SnmpValue {
        override val dataType: SnmpDataType
            get() = SnmpDataType.OBJECT_IDENTIFIER
    }

    data class IpAddress(val address: String) : SnmpValue {
        override val dataType: SnmpDataType
            get() = SnmpDataType.IP_ADDRESS
    }

    data object Null : SnmpValue {
        override val dataType: SnmpDataType
            get() = SnmpDataType.NULL
    }
}
