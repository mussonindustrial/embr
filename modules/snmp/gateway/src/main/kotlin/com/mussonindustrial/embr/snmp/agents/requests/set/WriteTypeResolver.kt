package com.mussonindustrial.embr.snmp.agents.requests.set

import com.mussonindustrial.embr.snmp.agents.objects.ObjectModel
import com.mussonindustrial.embr.snmp.agents.requests.get.SnmpReader
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.opc.types.SnmpDataType
import com.mussonindustrial.embr.snmp.util.completed
import java.util.concurrent.CompletableFuture

class WriteTypeResolver(private val model: ObjectModel, private val reader: SnmpReader) {

    fun resolve(writes: List<Pair<Oid, Any?>>): CompletableFuture<List<SnmpDataType>> =
        learnUnknownDataTypes(writes.map { (oid, _) -> oid }).thenApply {
            writes.map { (oid, value) -> dataTypeFor(oid, value) }
        }

    private fun learnUnknownDataTypes(oids: List<Oid>): CompletableFuture<Unit> {
        val unknownOids = oids.filter { model.describe(it) == null }
        if (unknownOids.isEmpty()) return completed(Unit)
        return reader.get(unknownOids).thenApply { results -> results.forEach(model::observe) }
    }

    private fun dataTypeFor(oid: Oid, value: Any?): SnmpDataType =
        model.describe(oid)?.dataType ?: model.siblingDataType(oid) ?: SnmpDataType.inferFrom(value)
}
