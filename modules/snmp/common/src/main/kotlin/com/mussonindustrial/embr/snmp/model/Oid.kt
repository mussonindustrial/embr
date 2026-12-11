package com.mussonindustrial.embr.snmp.model

class Oid private constructor(private val arcs: IntArray) : Comparable<Oid> {

    val size: Int
        get() = arcs.size

    val isRoot: Boolean
        get() = arcs.isEmpty()

    val numeric: String
        get() = arcs.joinToString(".") { it.toUInt().toString() }

    val dottedString: String
        get() = numeric

    val index: Int
        get() = arcs.last()

    val parent: Oid
        get() = Oid(arcs.copyOf(arcs.size - 1))

    operator fun get(position: Int): Int = arcs[position]

    fun toDottedString(): String = numeric

    fun toIntArray(): IntArray = arcs.copyOf()

    fun startsWith(prefix: Oid): Boolean =
        prefix.size <= size && (0 until prefix.size).all { arcs[it] == prefix.arcs[it] }

    fun child(arc: Int): Oid = Oid(arcs + arc)

    fun extendedBy(suffix: Oid): Oid = Oid(arcs + suffix.arcs)

    fun arcsAfter(prefix: Oid): Oid = Oid(arcs.copyOfRange(prefix.size, size))

    override fun compareTo(other: Oid): Int {
        for (position in 0 until minOf(size, other.size)) {
            val comparison = Integer.compareUnsigned(arcs[position], other.arcs[position])
            if (comparison != 0) return comparison
        }
        return size.compareTo(other.size)
    }

    override fun equals(other: Any?): Boolean = other is Oid && arcs.contentEquals(other.arcs)

    override fun hashCode(): Int = arcs.contentHashCode()

    override fun toString(): String = numeric

    companion object {
        val ROOT = Oid(IntArray(0))

        fun of(arcs: IntArray): Oid = Oid(arcs.copyOf())

        fun parse(text: String): Oid {
            val dotted = text.trim().removePrefix(".")
            if (dotted.isEmpty()) return ROOT
            return Oid(dotted.split(".").map { parseArc(it, text) }.toIntArray())
        }

        fun fromNumeric(dotted: String): Oid = parse(dotted)

        fun isOid(text: String): Boolean = runCatching { parse(text) }.isSuccess

        private fun parseArc(arc: String, text: String): Int =
            arc.toUIntOrNull()?.toInt()
                ?: throw IllegalArgumentException("'$text' is not a numeric OID.")
    }
}
