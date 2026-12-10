package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.objects.ObjectDescriptor
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.toSnmp4j
import org.snmp4j.smi.Null
import org.snmp4j.smi.VariableBinding

data class BindingSize(val requestSize: Int, val estimatedResponseSize: Int) {

    companion object {
        const val UNKNOWN_VALUE_SIZE_ESTIMATE = 64
        private val NULL_VALUE_SIZE = Null.instance.berLength

        fun of(oid: Oid, descriptor: ObjectDescriptor?): BindingSize {
            val requestSize = VariableBinding(oid.toSnmp4j()).berLength
            val valueSize = descriptor?.expectedSize ?: UNKNOWN_VALUE_SIZE_ESTIMATE
            return BindingSize(requestSize, requestSize - NULL_VALUE_SIZE + valueSize)
        }

        fun of(binding: VariableBinding): BindingSize =
            BindingSize(binding.berLength, binding.berLength)
    }
}
