package com.mussonindustrial.embr.snmp.model

class LruMap<K, V>(private val capacity: Int) :
    LinkedHashMap<K, V>(INITIAL_CAPACITY, LOAD_FACTOR, ACCESS_ORDER) {

    fun markRecentlyUsed(key: K) {
        get(key)
    }

    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>): Boolean = size > capacity

    private companion object {
        const val INITIAL_CAPACITY = 16
        const val LOAD_FACTOR = 0.75f
        const val ACCESS_ORDER = true
    }
}
