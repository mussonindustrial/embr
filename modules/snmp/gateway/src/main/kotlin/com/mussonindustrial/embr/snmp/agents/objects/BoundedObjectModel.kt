package com.mussonindustrial.embr.snmp.agents.objects

import com.mussonindustrial.embr.common.cache.LruCache
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ValuesRead
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentHandlers.Companion.handlers
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentState
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentStateKey
import com.mussonindustrial.embr.snmp.agents.values.SnmpDataType
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.agents.values.SnmpValue
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import java.util.EnumSet
import kotlin.math.max

class BoundedObjectModel(capacity: Int = DEFAULT_CAPACITY) : ObjectModel {

    private val pinnedOids = HashSet<String>()
    private val pinned = HashMap<String, ObjectModel.Descriptor>()
    private val recent = LruCache<String, ObjectModel.Descriptor>(capacity)
    private val childDataTypes = LruCache<String, EnumSet<SnmpDataType>>(capacity)

    override val size: Int
        @Synchronized get() = pinned.size + recent.size

    private val learned = SnmpAgentState(SnmpAgentStateKey.DATA_TYPES, 0)

    override val owns = listOf(learned)

    override val handlers =
        handlers(this) {
            on<ValuesRead> { read ->
                read.values.forEach { learnValue(it) }
                update(learned, size)
            }
        }

    private fun learnValue(result: OidValue<SnmpResult>) {
        val read = result.value
        if (read is SnmpResult.Value && read.value != SnmpValue.Null)
            learn(result.oid.numeric, read)
    }

    @Synchronized
    override fun describe(oid: Oid): ObjectModel.Descriptor? = descriptorOf(oid.numeric)

    @Synchronized
    override fun siblingDataType(oid: Oid): SnmpDataType? =
        childDataTypes[oid.numeric.parentKey()]?.singleOrNull()

    @Synchronized
    override fun pin(oids: Collection<Oid>) {
        oids
            .map { it.numeric }
            .forEach { key ->
                pinnedOids += key
                recent.remove(key)?.let { pinned[key] = it }
            }
    }

    @Synchronized
    override fun unpin(oids: Collection<Oid>) {
        oids
            .map { it.numeric }
            .forEach { key ->
                pinnedOids -= key
                pinned.remove(key)?.let { recent[key] = it }
            }
    }

    private fun learn(key: String, observed: SnmpResult.Value) {
        val dataType = observed.value.dataType
        val known = descriptorOf(key)?.takeIf { it.dataType == dataType }
        val descriptor =
            ObjectModel.Descriptor(dataType, max(observed.encodedSize, known?.expectedSize ?: 0))

        if (key in pinnedOids) pinned[key] = descriptor else recent[key] = descriptor
        childDataTypes.getOrPut(key.parentKey()) { EnumSet.noneOf(SnmpDataType::class.java) } +=
            dataType
    }

    private fun descriptorOf(key: String): ObjectModel.Descriptor? = pinned[key] ?: recent[key]

    private fun String.parentKey(): String = substringBeforeLast('.')

    companion object {
        const val DEFAULT_CAPACITY = 10_000
    }
}
