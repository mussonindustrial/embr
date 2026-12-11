package com.mussonindustrial.embr.snmp.mibs

class MibStringPool {

    private val chunks = ArrayList<ByteArray>()
    private var used = CHUNK_SIZE
    private val starts = IntColumn()
    private val lengths = IntColumn()
    private val hashes = IntColumn()
    private var table = IntArray(INITIAL_TABLE)

    val size: Int
        get() = starts.size

    fun id(text: String): Int {
        val encoded = text.toByteArray(Charsets.UTF_8)
        val hash = text.hashCode()
        var slot = hash and (table.size - 1)
        while (table[slot] != EMPTY) {
            val id = table[slot] - 1
            if (hashes[id] == hash && matches(id, encoded)) return id
            slot = (slot + 1) and (table.size - 1)
        }
        val id = append(encoded, hash)
        table[slot] = id + 1
        if (size * 2 > table.size) rehash()
        return id
    }

    operator fun get(id: Int): String =
        String(chunkOf(id), offsetOf(id), lengths[id], Charsets.UTF_8)

    fun compare(first: Int, second: Int): Int {
        val firstChunk = chunkOf(first)
        val secondChunk = chunkOf(second)
        val firstStart = offsetOf(first)
        val secondStart = offsetOf(second)
        val shared = minOf(lengths[first], lengths[second])
        for (offset in 0 until shared) {
            val difference =
                (firstChunk[firstStart + offset].toInt() and 0xFF) -
                    (secondChunk[secondStart + offset].toInt() and 0xFF)
            if (difference != 0) return difference
        }
        return lengths[first] - lengths[second]
    }

    private fun chunkOf(id: Int): ByteArray = chunks[starts[id] / CHUNK_SIZE]

    private fun offsetOf(id: Int): Int = starts[id] % CHUNK_SIZE

    private fun matches(id: Int, encoded: ByteArray): Boolean {
        if (lengths[id] != encoded.size) return false
        val chunk = chunkOf(id)
        val start = offsetOf(id)
        return encoded.indices.all { chunk[start + it] == encoded[it] }
    }

    private fun append(encoded: ByteArray, hash: Int): Int {
        if (chunks.isEmpty() || used + encoded.size > CHUNK_SIZE) {
            chunks += ByteArray(maxOf(CHUNK_SIZE, encoded.size))
            used = 0
        }
        encoded.copyInto(chunks.last(), used)
        hashes.add(hash)
        lengths.add(encoded.size)
        val id = starts.add((chunks.size - 1) * CHUNK_SIZE + used)
        used = if (encoded.size > CHUNK_SIZE) CHUNK_SIZE else used + encoded.size
        return id
    }

    private fun rehash() {
        table = IntArray(table.size * 2)
        for (id in 0 until size) {
            var slot = hashes[id] and (table.size - 1)
            while (table[slot] != EMPTY) slot = (slot + 1) and (table.size - 1)
            table[slot] = id + 1
        }
    }

    private companion object {
        const val EMPTY = 0
        const val CHUNK_SIZE = 1 shl 20
        const val INITIAL_TABLE = 1 shl 12
    }
}
