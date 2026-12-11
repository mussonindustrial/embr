package com.mussonindustrial.embr.snmp.agents.opc.browse

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEventBus
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestUrgency
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import org.eclipse.milo.opcua.sdk.server.items.DataItem
import org.eclipse.milo.opcua.stack.core.AttributeId
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue

class OidPolling(
    private val space: OidAddressSpace,
    private val events: SnmpAgentEventBus,
    private val executor: ScheduledExecutorService,
    private val clock: Clock,
    logger: LoggerEx,
) {

    private val logger = logger.createSubLogger(OidPolling::class.java)
    private val items = LinkedHashSet<DataItem>()
    private val groups = HashMap<Long, PollGroup>()

    @Synchronized
    fun add(added: List<DataItem>) {
        items += added
        regroup()
    }

    @Synchronized
    fun remove(removed: List<DataItem>) {
        items -= removed.toSet()
        regroup()
    }

    @Synchronized fun refresh() = regroup()

    @Synchronized
    fun shutdown() {
        groups.values.forEach { it.cancel() }
        groups.clear()
        items.clear()
    }

    private fun regroup() {
        val wanted =
            items
                .filter { it.isSamplingEnabled }
                .groupBy { it.samplingInterval.toLong().coerceAtLeast(MINIMUM_INTERVAL_MILLIS) }
        (groups.keys - wanted.keys).forEach { groups.remove(it)?.cancel() }
        wanted.forEach { (interval, groupItems) ->
            groups.getOrPut(interval) { PollGroup(interval) }.items = groupItems
        }
    }

    private inner class PollGroup(private val intervalMillis: Long) {

        @Volatile var items: List<DataItem> = emptyList()

        private val cycle = PollCycle(Duration.ofMillis(intervalMillis))
        private val schedule: ScheduledFuture<*> =
            executor.scheduleAtFixedRate(
                ::poll,
                0,
                intervalMillis,
                TimeUnit.MILLISECONDS,
            )

        fun cancel() = schedule.cancel(false)

        private fun poll() {
            val deadline = cycle.start(clock.instant())
            if (deadline == null) {
                events.publish(SnmpAgentEvent.PollCompleted(isOverloaded = true))
                return
            }
            val polled = items
            try {
                space
                    .readValues(
                        polled.map { it.readValueId },
                        RequestUrgency(RequestPriority.POLL, deadline),
                    )
                    .whenComplete { values, error ->
                        values?.zip(polled)?.forEach { (value, item) -> item.deliver(value) }
                        error?.let { logger.debug("Polling failed.", it) }
                        finish()
                    }
            } catch (e: RuntimeException) {
                logger.debug("Polling failed.", e)
                finish()
            }
        }

        private fun finish() {
            val isOnTime = cycle.finish(clock.instant())
            events.publish(SnmpAgentEvent.PollCompleted(isOverloaded = !isOnTime))
        }
    }

    private fun DataItem.deliver(value: DataValue) {
        val timestamps = timestampsToReturn
        setValue(
            when {
                timestamps == null -> value
                AttributeId.Value.isEqual(readValueId.attributeId) ->
                    DataValue.derivedValue(value, timestamps)
                else -> DataValue.derivedNonValue(value, timestamps)
            },
        )
    }

    class PollCycle(private val interval: Duration) {

        private var deadline: Instant? = null

        @Synchronized
        fun start(now: Instant): Instant? {
            if (deadline != null) return null
            return now.plus(interval).also { deadline = it }
        }

        @Synchronized
        fun finish(now: Instant): Boolean {
            val wasOnTime = deadline?.let { !now.isAfter(it) } ?: true
            deadline = null
            return wasOnTime
        }
    }

    private companion object {
        const val MINIMUM_INTERVAL_MILLIS = 10L
    }
}
