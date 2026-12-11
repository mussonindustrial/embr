package com.mussonindustrial.embr.snmp.mibs

import com.mussonindustrial.embr.snmp.model.Oid

class MibOids(size: Int) {

    private val starts = IntArray(size) { UNRESOLVED }
    private val lengths = IntArray(size)
    private val arcs = IntColumn()

    fun isResolved(row: Int): Boolean = starts[row] != UNRESOLVED

    fun isRoot(row: Int): Boolean = lengths[row] == 0

    fun set(row: Int, value: IntArray) {
        starts[row] = arcs.size
        lengths[row] = value.size
        value.forEach { arcs.add(it) }
    }

    fun arcsOf(row: Int): IntArray = IntArray(lengths[row]) { arcs[starts[row] + it] }

    fun oid(row: Int): Oid = Oid.of(arcsOf(row))

    fun compare(first: Int, second: Int): Int = compare(first, second, lengths[second])

    fun sameOid(first: Int, second: Int): Boolean = compare(first, second) == 0

    fun startsWith(row: Int, prefix: Int): Boolean =
        lengths[row] >= lengths[prefix] &&
            compare(row, prefix, lengths[prefix], lengths[prefix]) == 0

    fun compareToParentOf(row: Int, child: Int): Int = compare(row, child, lengths[child] - 1)

    private fun compare(
        first: Int,
        second: Int,
        secondLength: Int,
        firstLength: Int = lengths[first],
    ): Int {
        val shared = minOf(firstLength, secondLength)
        for (offset in 0 until shared) {
            val comparison =
                Integer.compareUnsigned(arcs[starts[first] + offset], arcs[starts[second] + offset])
            if (comparison != 0) return comparison
        }
        return firstLength.compareTo(secondLength)
    }

    private companion object {
        const val UNRESOLVED = -1
    }
}
