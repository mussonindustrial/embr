package com.mussonindustrial.embr.snmp.agents.reading

import com.mussonindustrial.embr.common.cache.LruCache
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.OidAnsweredAlone
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.OidFailedAlone
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.OidMissingAlone
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentHandlers.Companion.handlers
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentHandlers.Output
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentState
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentStateKey
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentStateOwner
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.util.Backoff
import java.time.Clock
import java.time.Duration
import java.time.Instant

class OidQuarantine(private val clock: Clock) : SnmpAgentStateOwner {

    private val entries = LruCache<Oid, Entry>(OidQuarantine.CAPACITY)

    val size: Int
        get() = entries.size

    private val held = SnmpAgentState(SnmpAgentStateKey.QUARANTINE, 0)

    override val owns = listOf(held)

    override val handlers =
        handlers(this) {
            on<OidFailedAlone> {
                hold(it.oid, it.result, OidQuarantine.FAILED_OID_BACKOFF, "it failed alone")
            }
            on<OidMissingAlone> {
                hold(
                    it.oid,
                    SnmpResult.NotFound,
                    OidQuarantine.MISSING_OID_BACKOFF,
                    "the agent does not have it",
                )
            }
            on<OidAnsweredAlone> { release(it.oid) }
        }

    fun isQuarantined(oid: Oid): Boolean = oid in entries

    fun heldResult(oid: Oid): SnmpResult? {
        val entry = entries[oid] ?: return null
        return entry.result.takeIf { clock.instant().isBefore(entry.retryAt) }
    }

    private fun Output.hold(oid: Oid, result: SnmpResult, backoff: Backoff, because: String) {
        val now = clock.instant()
        val previous = entries[oid]
        if (previous != null && now.isBefore(previous.retryAt)) return
        val next = previous?.backoff?.next() ?: backoff
        entries[oid] = Entry(result, next, now.plus(next.wait))
        if (previous != null) return
        update(held, entries.size)
        changed(SnmpAgentStateKey.QUARANTINE, ANSWERING, result, because, oid)
    }

    private fun Output.release(oid: Oid) {
        val released = entries.remove(oid) ?: return
        update(held, entries.size)
        changed(SnmpAgentStateKey.QUARANTINE, released.result, ANSWERING, "it answered", oid)
    }

    private class Entry(val result: SnmpResult, val backoff: Backoff, val retryAt: Instant)

    companion object {
        val FAILED_OID_BACKOFF = Backoff(Duration.ofSeconds(5), Duration.ofMinutes(5))
        val MISSING_OID_BACKOFF = Backoff(Duration.ofSeconds(5), Duration.ofMinutes(1))
        const val CAPACITY = 10_000
        private const val ANSWERING = "answering"
    }
}
