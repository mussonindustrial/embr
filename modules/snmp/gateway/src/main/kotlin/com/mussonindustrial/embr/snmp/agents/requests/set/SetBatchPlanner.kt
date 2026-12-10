package com.mussonindustrial.embr.snmp.agents.requests.set

import com.mussonindustrial.embr.snmp.agents.channel.SnmpAgentProfile
import org.snmp4j.smi.VariableBinding

class SetBatchPlanner(private val profile: SnmpAgentProfile) {

    fun plan(bindings: List<VariableBinding>, emptyPduSize: Int): List<List<VariableBinding>> {
        val maxSize = minOf(profile.maxRequestPduSize, profile.maxResponsePduSize)
        val batches = mutableListOf<MutableList<VariableBinding>>()
        var batchSize = 0

        bindings.forEach { binding ->
            val current = batches.lastOrNull()
            if (current != null && batchSize + binding.berLength <= maxSize) {
                current += binding
                batchSize += binding.berLength
            } else {
                batches += mutableListOf(binding)
                batchSize = emptyPduSize + SEQUENCE_LENGTH_HEADROOM + binding.berLength
            }
        }
        return batches
    }

    private companion object {
        const val SEQUENCE_LENGTH_HEADROOM = 4
    }
}
