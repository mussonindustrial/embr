package com.mussonindustrial.embr.snmp.mibs

import com.mussonindustrial.embr.snmp.model.Oid

class MibLink(
    private val strings: MibStringPool,
    private val rows: MibRows,
    private val allModules: MutableList<MibModule>,
    sourceProblems: List<MibProblem>,
) {
    private val problems = sourceProblems.toMutableList()
    private val selected = selectNewest()
    private val standardModules =
        allModules.filter { it.source.startsWith(MibSource.BUNDLED_PREFIX) }.map { it.name }.toSet()

    init {
        addRoots()
    }

    private val validRows =
        (0 until rows.size)
            .filter { selected[allModules[rows.module(it)].name] == rows.module(it) }
            .toIntArray()
    private val byModuleAndName =
        validRows.sortedWith(compareBy({ rows.module(it) }, { rows.name(it) })).toIntArray()
    private val byName = validRows.sortedBy { rows.name(it) }.toIntArray()
    private val oids = MibOids(rows.size)
    private val states = ByteArray(rows.size)

    init {
        validRows.forEach { oidOf(it) }
    }

    private val canonical =
        MibCanonical(
            rows,
            oids,
            validRows.filter { oids.isResolved(it) },
            allModules,
            standardModules,
        )

    val types = MibTypes(selected.mapValues { allModules[it.value] }, typesByName())

    val objectCount: Int
        get() = canonical.size

    val nameCount: Int
        get() = nameRows.size

    private val nameRows =
        validRows
            .filter { oids.isResolved(it) }
            .sortedWith { first, second ->
                strings.compare(rows.name(first), rows.name(second)).takeIf { it != 0 }
                    ?: allModules[rows.module(first)]
                        .name
                        .compareTo(allModules[rows.module(second)].name)
            }
            .toIntArray()

    val modules: List<Pair<String, String>> =
        selected.values.map { allModules[it] }.sortedBy { it.name }.map { it.name to it.source }

    fun moduleOf(position: Int): MibModule = allModules[rows.module(canonical.row(position))]

    fun nameOf(position: Int): String = strings[rows.name(canonical.row(position))]

    fun objectAt(position: Int, value: MibDefinition.Value?): MibObject {
        val row = canonical.row(position)
        val module = allModules[rows.module(row)]
        val type = value?.syntax?.let { types.resolve(module, it) }
        return MibObject(
            oids.oid(row),
            module.name,
            strings[rows.name(row)],
            canonical.kind(position),
            type?.dataType,
            type?.enums.orEmpty(),
            type?.displayHint,
            value?.units,
            value?.access,
            canonical.indexOf(position).map { strings[it] },
            value?.description,
        )
    }

    fun names(): Sequence<MibName> =
        nameRows.asSequence().map { row ->
            val module = allModules[rows.module(row)].name
            MibName(strings[rows.name(row)], module, oids.oid(row), module in standardModules)
        }

    fun problems(): List<MibProblem> =
        (problems + missingImports() + namingConflicts()).distinctBy { it.source to it.message }

    private fun oidOf(row: Int): IntArray? {
        when (states[row]) {
            DONE -> return if (oids.isResolved(row)) oids.arcsOf(row) else null
            RESOLVING ->
                return null.also {
                    problem(row, "'${strings[rows.name(row)]}' is defined in terms of itself.")
                }
        }
        states[row] = RESOLVING
        val parent = rows.parent(row)
        val base = if (parent == MibRows.NONE) IntArray(0) else baseOf(rows.module(row), parent)
        if (base == null) problem(row, "Cannot resolve '${strings[parent]}'.")
        base?.let { oids.set(row, rows.extend(it, row)) }
        states[row] = DONE
        return if (oids.isResolved(row)) oids.arcsOf(row) else null
    }

    private fun baseOf(module: Int, name: Int): IntArray? {
        rowIn(module, name)?.let {
            return oidOf(it)
        }
        val text = strings[name]
        allModules[module]
            .imports[text]
            ?.let { selected[it] }
            ?.let { source ->
                rowIn(source, name)?.let {
                    return oidOf(it)
                }
            }
        ROOTS[text]?.let {
            return it.toIntArray()
        }
        return rowsNamed(name).mapNotNull { oidOf(it) }.distinctBy { it.toList() }.singleOrNull()
    }

    private fun rowIn(module: Int, name: Int): Int? {
        val position =
            search(byModuleAndName) { row ->
                val byModule = rows.module(row).compareTo(module)
                if (byModule != 0) byModule else rows.name(row).compareTo(name)
            }
        return byModuleAndName.getOrNull(position)?.takeIf {
            rows.module(it) == module && rows.name(it) == name
        }
    }

    private fun rowsNamed(name: Int): List<Int> {
        val start = search(byName) { rows.name(it).compareTo(name) }
        return (start until byName.size).map { byName[it] }.takeWhile { rows.name(it) == name }
    }

    private fun search(sorted: IntArray, compare: (Int) -> Int): Int {
        var low = 0
        var high = sorted.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (compare(sorted[middle]) < 0) low = middle + 1 else high = middle
        }
        return low
    }

    private fun selectNewest(): Map<String, Int> =
        allModules.indices
            .groupBy { allModules[it].name }
            .mapValues { (name, versions) ->
                val newest = versions.sortedWith(compareBy(NEWEST_FIRST) { allModules[it] }).first()
                versions
                    .filter {
                        it != newest && !allModules[it].source.startsWith(MibSource.BUNDLED_PREFIX)
                    }
                    .forEach {
                        problems +=
                            MibProblem(
                                allModules[it].source,
                                0,
                                "$name is also defined in ${allModules[newest].source}; using that one.",
                            )
                    }
                newest
            }

    private fun addRoots() {
        val module = selected[ROOT_MODULE] ?: return
        ROOTS.forEach { (name, oid) -> rows.addRoot(module, name, oid[0]) }
    }

    private fun typesByName(): Map<String, List<MibModule>> {
        val owners = HashMap<String, MutableList<MibModule>>()
        selected.values.forEach { index ->
            val module = allModules[index]
            module.types.keys.forEach { owners.getOrPut(it) { mutableListOf() } += module }
        }
        return owners
    }

    private fun missingImports(): List<MibProblem> =
        selected.values
            .map { allModules[it] }
            .flatMap { module ->
                module.imports.values
                    .distinct()
                    .filter { it !in selected }
                    .map {
                        MibProblem(
                            module.source,
                            0,
                            "${module.name}: Imports from $it, which is not loaded.",
                        )
                    }
            }

    private fun namingConflicts(): List<MibProblem> =
        canonical.conflicts.map { (pair, conflicting) ->
            val (renamed, kept) = pair.first.let { allModules[it] } to allModules[pair.second]
            MibProblem(
                renamed.source,
                0,
                "${renamed.name} names ${conflicting.size} OIDs differently from ${kept.name} " +
                    "(first ${conflicting.first()}); using the names from ${kept.name}.",
            )
        }

    private fun problem(row: Int, message: String) {
        val module = allModules[rows.module(row)]
        problems += MibProblem(module.source, rows.line(row), "${module.name}: $message")
    }

    private companion object {
        const val RESOLVING: Byte = 1
        const val DONE: Byte = 2
        const val ROOT_MODULE = "SNMPv2-SMI"
        val ROOTS =
            mapOf(
                "ccitt" to Oid.parse("0"),
                "iso" to Oid.parse("1"),
                "joint-iso-ccitt" to Oid.parse("2"),
            )
        val NEWEST_FIRST =
            compareByDescending<MibModule> { it.revision }
                .thenBy { it.source.startsWith(MibSource.BUNDLED_PREFIX) }
                .thenBy { it.source }
    }
}
