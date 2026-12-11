package com.mussonindustrial.embr.snmp.agents.reading

import com.mussonindustrial.embr.snmp.agents.capabilities.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.objects.ObjectModel
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.util.toSnmp4j
import org.snmp4j.smi.Null
import org.snmp4j.smi.VariableBinding

class PduPacker(private val profile: SnmpAgentProfile, private val model: ObjectModel) {

    fun sizeOf(oid: Oid): BindingSize = BindingSize.of(oid, model.describe(oid))

    fun <T> fits(items: List<T>, emptyPduSize: Int, sizeOf: (T) -> BindingSize): Boolean =
        pack(items, emptyPduSize, sizeOf).size <= 1

    fun <T> pack(items: List<T>, emptyPduSize: Int, sizeOf: (T) -> BindingSize): List<List<T>> {
        val batches = mutableListOf<MutableList<T>>()
        var requestSize = 0
        var responseSize = 0
        items.forEach { item ->
            val size = sizeOf(item)
            val current = batches.lastOrNull()
            if (
                current != null &&
                    current.size < profile.maxBindingsPerRequest &&
                    requestSize + size.requestSize <= profile.maxRequestPduSize &&
                    responseSize + size.estimatedResponseSize <= profile.maxResponsePduSize
            ) {
                current += item
                requestSize += size.requestSize
                responseSize += size.estimatedResponseSize
            } else {
                batches += mutableListOf(item)
                requestSize = emptySize(emptyPduSize) + size.requestSize
                responseSize = emptySize(emptyPduSize) + size.estimatedResponseSize
            }
        }
        return batches
    }

    fun estimatedResponseSize(sizes: List<BindingSize>, emptyPduSize: Int): Int =
        emptySize(emptyPduSize) + sizes.sumOf { it.estimatedResponseSize }

    private fun emptySize(emptyPduSize: Int): Int = emptyPduSize + SEQUENCE_LENGTH_HEADROOM

    private companion object {
        const val SEQUENCE_LENGTH_HEADROOM = 4
    }

    data class BindingSize(val requestSize: Int, val estimatedResponseSize: Int) {

        companion object {
            private const val UNKNOWN_VALUE_SIZE_ESTIMATE = 64
            private val NULL_VALUE_SIZE = Null.instance.berLength

            fun of(oid: Oid, descriptor: ObjectModel.Descriptor?): BindingSize {
                val requestSize = VariableBinding(oid.toSnmp4j()).berLength
                val valueSize = descriptor?.expectedSize ?: UNKNOWN_VALUE_SIZE_ESTIMATE
                return BindingSize(requestSize, requestSize - NULL_VALUE_SIZE + valueSize)
            }

            fun of(binding: VariableBinding): BindingSize =
                BindingSize(binding.berLength, binding.berLength)
        }
    }
}
