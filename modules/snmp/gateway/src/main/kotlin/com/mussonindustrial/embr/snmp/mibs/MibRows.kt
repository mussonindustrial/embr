package com.mussonindustrial.embr.snmp.mibs

class MibRows(private val strings: MibStringPool) {

    private val modules = IntColumn()
    private val names = IntColumn()
    private val parents = IntColumn()
    private val arcStarts = IntColumn()
    private val arcCounts = IntColumn()
    private val kinds = IntColumn()
    private val augmentsNames = IntColumn()
    private val lines = IntColumn()
    private val arcs = IntColumn()
    private val indexes = HashMap<Int, IntArray>()

    val size: Int
        get() = names.size

    fun add(module: Int, value: MibDefinition.Value): Boolean {
        val first = value.oid.firstOrNull() ?: return false
        if (value.oid.drop(1).any { it.number == null }) return false
        val leading = if (first.number != null) listOf(first.number) else emptyList()
        val numbers = leading + value.oid.drop(1).map { it.number!! }
        val row =
            append(
                module,
                value.name,
                if (first.number == null) first.name else null,
                numbers.map { it.toInt() },
                kindOf(value),
                value.line,
            )
        augmentsNames[row] = value.augments?.let { strings.id(it) } ?: NONE
        if (value.index.isNotEmpty()) indexes[row] = value.index.map { strings.id(it) }.toIntArray()
        return true
    }

    fun addRoot(module: Int, name: String, arc: Int) {
        append(module, name, null, listOf(arc), MibObject.Kind.NODE, 0)
    }

    fun module(row: Int): Int = modules[row]

    fun name(row: Int): Int = names[row]

    fun parent(row: Int): Int = parents[row]

    fun kind(row: Int): MibObject.Kind = MibObject.Kind.entries[kinds[row]]

    fun augments(row: Int): Int = augmentsNames[row]

    fun line(row: Int): Int = lines[row]

    fun index(row: Int): IntArray? = indexes[row]

    fun extend(base: IntArray, row: Int): IntArray =
        base + IntArray(arcCounts[row]) { arcs[arcStarts[row] + it] }

    private fun append(
        module: Int,
        name: String,
        parent: String?,
        numbers: List<Int>,
        kind: MibObject.Kind,
        line: Int,
    ): Int {
        modules.add(module)
        parents.add(parent?.let { strings.id(it) } ?: NONE)
        arcStarts.add(arcs.size)
        arcCounts.add(numbers.size)
        numbers.forEach { arcs.add(it) }
        kinds.add(kind.ordinal)
        augmentsNames.add(NONE)
        lines.add(line)
        return names.add(strings.id(name))
    }

    private fun kindOf(value: MibDefinition.Value): MibObject.Kind =
        when {
            value.macro == OBJECT_TYPE && value.syntax?.type == SmiReader.SEQUENCE_OF ->
                MibObject.Kind.TABLE
            value.macro == OBJECT_TYPE && (value.index.isNotEmpty() || value.augments != null) ->
                MibObject.Kind.ROW
            value.macro == OBJECT_TYPE -> MibObject.Kind.SCALAR
            value.macro == "NOTIFICATION-TYPE" -> MibObject.Kind.NOTIFICATION
            value.macro in NODE_MACROS -> MibObject.Kind.NODE
            else -> MibObject.Kind.OTHER
        }

    companion object {
        const val NONE = -1
        private const val OBJECT_TYPE = "OBJECT-TYPE"
        private val NODE_MACROS = setOf("OBJECT IDENTIFIER", "MODULE-IDENTITY", "OBJECT-IDENTITY")
    }
}
