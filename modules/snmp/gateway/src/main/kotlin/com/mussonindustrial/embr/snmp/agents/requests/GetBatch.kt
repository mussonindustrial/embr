package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.model.Oid

class GetBatch(emptyPduSize: Int) {

    val oids = mutableListOf<Oid>()

    var requestSize = emptyPduSize + SEQUENCE_LENGTH_HEADROOM
        private set

    var estimatedResponseSize = emptyPduSize + SEQUENCE_LENGTH_HEADROOM
        private set

    fun fits(binding: BindingSize, profile: SnmpAgentProfile): Boolean =
        requestSize + binding.requestSize <= profile.maxRequestPduSize &&
            estimatedResponseSize + binding.estimatedResponseSize <= profile.maxResponsePduSize

    fun add(oid: Oid, binding: BindingSize) {
        oids += oid
        requestSize += binding.requestSize
        estimatedResponseSize += binding.estimatedResponseSize
    }

    companion object {
        private const val SEQUENCE_LENGTH_HEADROOM = 4
    }
}
