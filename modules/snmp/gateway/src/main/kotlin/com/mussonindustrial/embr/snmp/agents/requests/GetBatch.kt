package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.model.ObjectModel
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.toSnmp4j
import org.snmp4j.smi.Null
import org.snmp4j.smi.VariableBinding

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

data class BindingSize(val requestSize: Int, val estimatedResponseSize: Int) {

    companion object {
        const val UNKNOWN_VALUE_SIZE_ESTIMATE = 64
        private val NULL_VALUE_SIZE = Null.instance.berLength

        fun of(oid: Oid, descriptor: ObjectModel.Descriptor): BindingSize {
            val requestSize = VariableBinding(oid.toSnmp4j()).berLength
            val valueSize =
                (descriptor as? ObjectModel.ValueDescriptor)?.expectedSize
                    ?: UNKNOWN_VALUE_SIZE_ESTIMATE
            return BindingSize(requestSize, requestSize - NULL_VALUE_SIZE + valueSize)
        }
    }
}
