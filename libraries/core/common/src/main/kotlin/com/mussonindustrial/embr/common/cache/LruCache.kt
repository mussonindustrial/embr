package com.mussonindustrial.embr.common.cache

import java.util.Collections

class LruCache<K, V>(
    private val capacity: Int,
    initialCapacity: Int = minOf(capacity, DEFAULT_INITIAL_CAPACITY),
) {

    private val entries =
        Collections.synchronizedMap(
            object : LinkedHashMap<K, V>(initialCapacity, LOAD_FACTOR, ACCESS_ORDER) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>): Boolean {
                    return size > capacity
                }
            },
        )

    val size: Int
        get() = entries.size

    operator fun get(key: K): V? {
        return entries[key]
    }

    operator fun set(key: K, value: V) {
        entries[key] = value
    }

    operator fun contains(key: K): Boolean = entries.containsKey(key)

    fun getOrPut(key: K, defaultValue: () -> V): V =
        synchronized(entries) { entries.getOrPut(key, defaultValue) }

    fun remove(key: K): V? = entries.remove(key)

    fun markRecentlyUsed(key: K) {
        entries[key]
    }

    fun valuesLeastRecentFirst(): List<V> = synchronized(entries) { entries.values.toList() }

    private companion object {
        const val DEFAULT_INITIAL_CAPACITY = 16
        const val LOAD_FACTOR = 0.75f
        const val ACCESS_ORDER = true
    }
}
