package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.channel.SnmpAgentProfile

class PduPacker(private val profile: SnmpAgentProfile) {

    fun <T> pack(items: List<T>, emptyPduSize: Int, sizeOf: (T) -> BindingSize): List<List<T>> {
        val batches = mutableListOf<MutableList<T>>()
        var requestSize = 0
        var responseSize = 0
        items.forEach { item ->
            val size = sizeOf(item)
            val current = batches.lastOrNull()
            if (
                current != null &&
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
}
