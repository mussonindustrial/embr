package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.common.cache.LruCache
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.util.Backoff
import java.time.Clock
import java.time.Instant

class OidQuarantine(private val clock: Clock) {

    private val entries = LruCache<Oid, Entry>(SnmpAgentProfile.QUARANTINE_CAPACITY)

    val size: Int
        get() = entries.size

    fun isQuarantined(oid: Oid): Boolean = oid in entries

    fun heldResult(oid: Oid): SnmpResult? {
        val entry = entries[oid] ?: return null
        return entry.result.takeIf { clock.instant().isBefore(entry.retryAt) }
    }

    @Synchronized
    fun hold(oid: Oid, result: SnmpResult, backoff: Backoff): Boolean {
        val now = clock.instant()
        val previous = entries[oid]
        if (previous != null && now.isBefore(previous.retryAt)) return false
        val next = previous?.backoff?.next() ?: backoff
        entries[oid] = Entry(result, next, now.plus(next.wait))
        return previous == null
    }

    fun release(oid: Oid) {
        entries.remove(oid)
    }

    private class Entry(val result: SnmpResult, val backoff: Backoff, val retryAt: Instant)
}
