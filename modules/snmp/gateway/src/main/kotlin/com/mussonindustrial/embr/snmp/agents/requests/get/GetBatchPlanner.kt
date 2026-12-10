package com.mussonindustrial.embr.snmp.agents.requests.get

import com.mussonindustrial.embr.snmp.agents.channel.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.objects.ObjectModel
import com.mussonindustrial.embr.snmp.agents.requests.BindingSize
import com.mussonindustrial.embr.snmp.model.Oid

class GetBatchPlanner(private val profile: SnmpAgentProfile, private val model: ObjectModel) {

    fun plan(oids: List<Oid>, emptyPduSize: Int): List<List<Oid>> {
        val batches = mutableListOf<GetBatch>()
        oids.forEach { oid ->
            val binding = BindingSize.of(oid, model.describe(oid))
            val current = batches.lastOrNull()
            if (current != null && current.fits(binding, profile)) {
                current.add(oid, binding)
            } else {
                batches += GetBatch(emptyPduSize).apply { add(oid, binding) }
            }
        }
        return batches.map { it.oids }
    }

    fun estimateResponseSize(oids: List<Oid>, emptyPduSize: Int): Int {
        val batch = GetBatch(emptyPduSize)
        oids.forEach { oid ->
            batch.add(oid, BindingSize.of(oid, model.describe(oid)))
        }
        return batch.estimatedResponseSize
    }
}
