package com.mussonindustrial.embr.snmp.mibs

import com.mussonindustrial.embr.snmp.model.Oid

class MibCanonical(
    private val rows: MibRows,
    private val oids: MibOids,
    resolvedRows: List<Int>,
    private val modules: List<MibModule>,
    private val standardModules: Set<String>,
) {
    val conflicts = HashMap<Pair<Int, Int>, MutableList<Oid>>()
    private val byOid = resolvedRows.sortedWith { a, b -> oids.compare(a, b) }.toIntArray()
    private val chosen = chooseAll()
    private val objectRows: IntArray
    private val kinds: Array<MibObject.Kind>

    init {
        val kept = IntColumn()
        val keptKinds = ArrayList<MibObject.Kind>()
        chosen.forEachIndexed { position, row ->
            val parentKind = parentOf(position)?.let { rows.kind(it) }
            val kind = rows.kind(row)
            if (kind == MibObject.Kind.NODE && parentKind == MibObject.Kind.SCALAR)
                return@forEachIndexed
            kept.add(row)
            keptKinds +=
                if (kind == MibObject.Kind.SCALAR && parentKind == MibObject.Kind.ROW)
                    MibObject.Kind.COLUMN
                else kind
        }
        objectRows = kept.toArray()
        kinds = keptKinds.toTypedArray()
    }

    private val rowsByName =
        objectRows.indices
            .filter { kinds[it] == MibObject.Kind.ROW }
            .groupBy { rows.name(objectRows[it]) }

    val size: Int
        get() = objectRows.size

    fun row(position: Int): Int = objectRows[position]

    fun kind(position: Int): MibObject.Kind = kinds[position]

    fun indexOf(position: Int): IntArray {
        if (kinds[position] != MibObject.Kind.ROW) return EMPTY
        val row = objectRows[position]
        rows.index(row)?.let {
            return it
        }
        val augmented = rowsByName[rows.augments(row)]?.singleOrNull() ?: return EMPTY
        return rows.index(objectRows[augmented]) ?: EMPTY
    }

    private fun chooseAll(): IntArray {
        val chosen = IntColumn()
        var start = 0
        while (start < byOid.size) {
            val first = byOid[start]
            var end = start + 1
            while (end < byOid.size && oids.sameOid(byOid[end], first)) end++
            chosen.add(choose((start until end).map { byOid[it] }, end, first))
            start = end
        }
        return chosen.toArray()
    }

    private fun choose(candidates: List<Int>, end: Int, first: Int): Int {
        if (candidates.size == 1) return candidates.single()
        val beneath = definedBeneath(candidates, end, first)
        val chosen = candidates.sortedWith(preference(beneath)).first()
        candidates
            .filter { rows.name(it) != rows.name(chosen) }
            .forEach {
                conflicts.getOrPut(rows.module(it) to rows.module(chosen)) { mutableListOf() } +=
                    oids.oid(first)
            }
        return chosen
    }

    private fun definedBeneath(candidates: List<Int>, end: Int, first: Int): Map<Int, Int> {
        val candidateModules = candidates.map { rows.module(it) }.toSet()
        if (candidateModules.size !in 2..MAX_COUNTED_MODULES) return emptyMap()
        val counts = HashMap<Int, Int>()
        var position = end
        while (position < byOid.size && oids.startsWith(byOid[position], first)) {
            val module = rows.module(byOid[position])
            if (module in candidateModules) counts[module] = (counts[module] ?: 0) + 1
            position++
        }
        return counts
    }

    private fun preference(beneath: Map<Int, Int>): Comparator<Int> =
        compareBy<Int> { KIND_RANK.indexOf(rows.kind(it)) }
            .thenByDescending { beneath[rows.module(it)] ?: 0 }
            .thenByDescending { modules[rows.module(it)].name in standardModules }
            .thenByDescending { modules[rows.module(it)].isSmiV2 }
            .thenByDescending { modules[rows.module(it)].revision }
            .thenBy { modules[rows.module(it)].source.startsWith(MibSource.BUNDLED_PREFIX) }
            .thenBy { modules[rows.module(it)].name }

    private fun parentOf(position: Int): Int? {
        val row = chosen[position]
        if (oids.isRoot(row)) return null
        var low = 0
        var high = position - 1
        while (low <= high) {
            val middle = (low + high) ushr 1
            val comparison = oids.compareToParentOf(chosen[middle], row)
            when {
                comparison < 0 -> low = middle + 1
                comparison > 0 -> high = middle - 1
                else -> return chosen[middle]
            }
        }
        return null
    }

    private companion object {
        const val MAX_COUNTED_MODULES = 8
        val EMPTY = IntArray(0)
        val KIND_RANK =
            listOf(
                MibObject.Kind.TABLE,
                MibObject.Kind.ROW,
                MibObject.Kind.COLUMN,
                MibObject.Kind.SCALAR,
                MibObject.Kind.NOTIFICATION,
                MibObject.Kind.NODE,
                MibObject.Kind.OTHER,
            )
    }
}
