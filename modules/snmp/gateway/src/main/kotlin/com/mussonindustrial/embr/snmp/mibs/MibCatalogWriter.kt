package com.mussonindustrial.embr.snmp.mibs

import com.mussonindustrial.embr.snmp.model.Oid
import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.io.OutputStream

class MibCatalogWriter(output: OutputStream, private val objectCount: Int) {

    private val out = DataOutputStream(BufferedOutputStream(output, BUFFER_SIZE))
    private val strings = MibStringPool()
    private val stringOffsets = IntColumn()
    private val objectOffsets = IntArray(objectCount) { -1 }

    init {
        out.writeInt(MibCatalog.MAGIC)
    }

    fun writeObject(position: Int, mibObject: MibObject) {
        val ids =
            listOf(mibObject.module, mibObject.name).map { pooled(it) } +
                listOf(mibObject.access, mibObject.units, mibObject.displayHint).map {
                    optional(it)
                }
        val index = mibObject.index.map { pooled(it) }
        val enums = mibObject.enums.map { (value, label) -> value to pooled(label) }
        objectOffsets[position] = out.size()
        writeOid(mibObject.oid)
        ids.forEach { writeVarInt(it) }
        out.writeByte(mibObject.kind.ordinal)
        out.writeByte(mibObject.dataType?.ordinal?.plus(1) ?: 0)
        writeVarInt(index.size)
        index.forEach { writeVarInt(it) }
        writeVarInt(enums.size)
        enums.forEach { (value, label) ->
            writeVarLong(value)
            writeVarInt(label)
        }
        writeText(mibObject.description)
    }

    fun finish(link: MibLink, fingerprint: String) {
        check(objectOffsets.none { it < 0 }) { "Every object must be written before finishing." }
        val nameOffsets = IntArray(link.nameCount)
        link.names().forEachIndexed { position, entry ->
            val name = pooled(entry.name)
            val module = pooled(entry.module)
            nameOffsets[position] = out.size()
            writeVarInt(name)
            writeVarInt(module)
            out.writeByte(if (entry.isStandard) 1 else 0)
            writeOid(entry.oid)
        }
        val moduleIds = link.modules.map { (name, source) -> pooled(name) to pooled(source) }
        val problems = link.problems()
        val problemsOffset = out.size()
        writeVarInt(problems.size)
        problems.forEach {
            writeText(it.source)
            writeVarInt(it.line)
            writeText(it.message)
        }
        val fingerprintId = pooled(fingerprint)
        val tables =
            listOf(
                stringOffsets.toArray(),
                objectOffsets,
                nameOffsets,
                moduleIds.flatMap { listOf(it.first, it.second) }.toIntArray(),
            )
        val tableOffsets = tables.map { table -> out.size().also { table.forEach(out::writeInt) } }
        tables.zip(tableOffsets).forEach { (table, offset) ->
            out.writeInt(offset)
            out.writeInt(table.size)
        }
        out.writeInt(problemsOffset)
        out.writeInt(fingerprintId)
        out.writeInt(MibCatalog.VERSION)
        out.writeInt(MibCatalog.MAGIC)
        out.flush()
    }

    private fun optional(text: String?): Int = text?.let { pooled(it) + 1 } ?: 0

    private fun pooled(text: String): Int {
        val id = strings.id(text)
        if (id == stringOffsets.size) {
            stringOffsets.add(out.size())
            writeText(text)
        }
        return id
    }

    private fun writeOid(oid: Oid) {
        writeVarInt(oid.size)
        for (position in 0 until oid.size) writeVarLong(oid[position].toUInt().toLong())
    }

    private fun writeText(text: String?) {
        if (text == null) return writeVarInt(0)
        val bytes = text.toByteArray(Charsets.UTF_8)
        writeVarInt(bytes.size + 1)
        out.write(bytes)
    }

    private fun writeVarInt(value: Int) = writeVarLong(value.toLong())

    private fun writeVarLong(value: Long) {
        var remaining = (value shl 1) xor (value shr 63)
        while (remaining and 0x7FL.inv() != 0L) {
            out.writeByte(((remaining and 0x7F) or 0x80).toInt())
            remaining = remaining ushr 7
        }
        out.writeByte(remaining.toInt())
    }

    private companion object {
        const val BUFFER_SIZE = 1 shl 16
    }
}
