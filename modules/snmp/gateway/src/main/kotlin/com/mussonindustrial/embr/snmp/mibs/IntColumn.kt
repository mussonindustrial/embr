package com.mussonindustrial.embr.snmp.mibs

class IntColumn {

    private val chunks = ArrayList<IntArray>()

    var size = 0
        private set

    fun add(value: Int): Int {
        if (size == chunks.size * CHUNK_SIZE) chunks += IntArray(CHUNK_SIZE)
        chunks[size ushr CHUNK_BITS][size and CHUNK_MASK] = value
        return size++
    }

    operator fun get(position: Int): Int = chunks[position ushr CHUNK_BITS][position and CHUNK_MASK]

    operator fun set(position: Int, value: Int) {
        chunks[position ushr CHUNK_BITS][position and CHUNK_MASK] = value
    }

    fun toArray(): IntArray = IntArray(size) { get(it) }

    private companion object {
        const val CHUNK_BITS = 14
        const val CHUNK_SIZE = 1 shl CHUNK_BITS
        const val CHUNK_MASK = CHUNK_SIZE - 1
    }
}
