package com.mussonindustrial.embr.snmp.agents.events

import com.inductiveautomation.ignition.common.util.LoggerEx
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit

class SnmpAgentAdaptationLog(
    private val clock: Clock,
    logger: LoggerEx,
    private val capacity: Int = SnmpAgentAdaptationLog.CAPACITY,
) {
    private val logger = logger.createSubLogger(SnmpAgentAdaptationLog::class.java)
    private val entries = ArrayDeque<Entry>()
    private var recorded = 0L

    val count: Long
        @Synchronized get() = recorded

    val latest: Entry?
        @Synchronized get() = entries.lastOrNull()

    @Synchronized fun entries(): List<Entry> = entries.toList()

    @Synchronized
    fun record(adaptation: SnmpAgentAdaptation) {
        if (adaptation.key.log == SnmpAgentStateKey.LogPolicy.NEVER) return
        val now = clock.instant()
        val last = entries.lastOrNull()
        val entry =
            if (
                adaptation.key.log == SnmpAgentStateKey.LogPolicy.COLLAPSE_REPEATS &&
                    last?.adaptation?.key == adaptation.key
            ) {
                entries.removeLast()
                Entry(now, adaptation, last.repeats + 1)
            } else {
                Entry(now, adaptation, 1)
            }
        entries += entry
        if (entries.size > capacity) entries.removeFirst()
        recorded++
        logger.debug(entry.description)
    }

    data class Entry(val at: Instant, val adaptation: SnmpAgentAdaptation, val repeats: Int) {
        val description: String
            get() {
                val times = if (repeats > 1) " (×$repeats)" else ""
                return "${at.truncatedTo(ChronoUnit.SECONDS)} ${adaptation.description}$times"
            }
    }

    companion object {
        const val CAPACITY = 50
    }
}
