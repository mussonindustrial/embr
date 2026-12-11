package com.mussonindustrial.embr.snmp.mibs

import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.opc.types.SnmpDataType
import java.nio.ByteBuffer

class MibCatalog(private val buffer: ByteBuffer) {

    private val trailer = buffer.limit() - TRAILER_SIZE

    init {
        require(buffer.limit() >= TRAILER_SIZE + Int.SIZE_BYTES && buffer.getInt(0) == MAGIC) {
            "Not an MIB catalog."
        }
        require(buffer.getInt(buffer.limit() - Int.SIZE_BYTES) == MAGIC) {
            "The MIB catalog is incomplete."
        }
        require(buffer.getInt(buffer.limit() - 2 * Int.SIZE_BYTES) == VERSION) {
            "The MIB catalog was written by another version."
        }
    }

    private val strings = table(STRINGS)
    private val objects = table(OBJECTS)
    private val names = table(NAMES)
    private val moduleTable = table(MODULES)

    val objectCount: Int
        get() = objects.size

    val nameCount: Int
        get() = names.size

    val fingerprint: String
        get() = string(buffer.getInt(trailer + FINGERPRINT))

    val modules: List<Pair<String, String>>
        get() =
            (0 until moduleTable.size / 2).map {
                string(moduleTable.at(2 * it)) to string(moduleTable.at(2 * it + 1))
            }

    val problems: List<MibProblem>
        get() {
            val cursor = Cursor(buffer.getInt(trailer + PROBLEMS))
            return List(cursor.varInt()) {
                MibProblem(cursor.text().orEmpty(), cursor.varInt(), cursor.text().orEmpty())
            }
        }

    fun oidOfObject(position: Int): Oid = Cursor(objects.at(position)).oid()

    fun objectAt(position: Int): MibObject {
        val cursor = Cursor(objects.at(position))
        val oid = cursor.oid()
        val module = string(cursor.varInt())
        val name = string(cursor.varInt())
        val access = optionalString(cursor.varInt())
        val units = optionalString(cursor.varInt())
        val displayHint = optionalString(cursor.varInt())
        val kind = MibObject.Kind.entries[cursor.byte()]
        val dataType = cursor.byte().takeIf { it > 0 }?.let { SnmpDataType.entries[it - 1] }
        val index = List(cursor.varInt()) { string(cursor.varInt()) }
        val enums = linkedMapOf<Long, String>()
        repeat(cursor.varInt()) { enums[cursor.varLong()] = string(cursor.varInt()) }
        val description = cursor.text()
        return MibObject(
            oid,
            module,
            name,
            kind,
            dataType,
            enums,
            displayHint,
            units,
            access,
            index,
            description,
        )
    }

    fun findObject(oid: Oid): Int? {
        var low = 0
        var high = objects.size - 1
        while (low <= high) {
            val middle = (low + high) ushr 1
            val comparison = oidOfObject(middle).compareTo(oid)
            when {
                comparison < 0 -> low = middle + 1
                comparison > 0 -> high = middle - 1
                else -> return middle
            }
        }
        return null
    }

    fun namesCalled(name: String): List<MibName> {
        var low = 0
        var high = names.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (nameAt(middle) < name) low = middle + 1 else high = middle
        }
        return generateSequence(low) { it + 1 }
            .takeWhile { it < names.size && nameAt(it) == name }
            .map { entryAt(it) }
            .toList()
    }

    private fun nameAt(position: Int): String = string(Cursor(names.at(position)).varInt())

    private fun entryAt(position: Int): MibName {
        val cursor = Cursor(names.at(position))
        val name = string(cursor.varInt())
        val module = string(cursor.varInt())
        val isStandard = cursor.byte() == 1
        return MibName(name, module, cursor.oid(), isStandard)
    }

    private fun string(id: Int): String = Cursor(strings.at(id)).text().orEmpty()

    private fun optionalString(id: Int): String? = if (id == 0) null else string(id - 1)

    private fun table(number: Int): Table {
        val entry = trailer + number * 2 * Int.SIZE_BYTES
        return Table(buffer.getInt(entry), buffer.getInt(entry + Int.SIZE_BYTES))
    }

    private inner class Table(private val offset: Int, val size: Int) {
        fun at(position: Int): Int = buffer.getInt(offset + position * Int.SIZE_BYTES)
    }

    private inner class Cursor(private var position: Int) {
        fun byte(): Int = buffer.get(position++).toInt() and 0xFF

        fun varInt(): Int = varLong().toInt()

        fun varLong(): Long {
            var result = 0L
            var shift = 0
            while (true) {
                val next = byte()
                result = result or ((next and 0x7F).toLong() shl shift)
                if (next and 0x80 == 0) break
                shift += 7
            }
            return (result ushr 1) xor -(result and 1)
        }

        fun oid(): Oid = Oid.of(IntArray(varInt()) { varLong().toInt() })

        fun text(): String? {
            val length = varInt()
            if (length == 0) return null
            val bytes = ByteArray(length - 1)
            buffer.get(position, bytes)
            position += bytes.size
            return String(bytes, Charsets.UTF_8)
        }
    }

    companion object {
        const val MAGIC = 0x454D4942
        const val VERSION = 1
        private const val STRINGS = 0
        private const val OBJECTS = 1
        private const val NAMES = 2
        private const val MODULES = 3
        private const val PROBLEMS = 8 * Int.SIZE_BYTES
        private const val FINGERPRINT = 9 * Int.SIZE_BYTES
        private const val TRAILER_SIZE = 12 * Int.SIZE_BYTES
    }
}
