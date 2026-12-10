package com.mussonindustrial.embr.snmp.model

open class NumericOid(arcs: IntArray) : Oid {

    private val arcs = arcs.copyOf()

    override val numeric: String = arcs.joinToString(".") { it.toUInt().toString() }

    override val symbolicName: String
        get() = "unknownSymbol[$numeric]"

    override val index: Int
        get() = arcs.last()

    override val parent: NumericOid
        get() = NumericOid(arcs.copyOf(arcs.size - 1))

    fun toIntArray(): IntArray = arcs.copyOf()

    override fun equals(other: Any?): Boolean =
        other is NumericOid && arcs.contentEquals(other.arcs) && suffixOf(this) == suffixOf(other)

    override fun hashCode(): Int = 31 * arcs.contentHashCode() + suffixOf(this).hashCode()

    override fun toString(): String = numeric

    companion object {
        fun parse(text: String): NumericOid = NumericOid(parseArcs(text))

        internal fun parseArcs(text: String): IntArray {
            val dotted = text.trim().removePrefix(".")
            if (dotted.isEmpty()) return IntArray(0)
            return dotted
                .split(".")
                .map {
                    it.toUIntOrNull()?.toInt()
                        ?: throw IllegalArgumentException("'$text' is not a numeric OID.")
                }
                .toIntArray()
        }

        private fun suffixOf(oid: NumericOid): String? = (oid as? ExtendedOid)?.suffix
    }
}
