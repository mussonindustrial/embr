package com.mussonindustrial.embr.snmp.agents.client

import com.mussonindustrial.embr.snmp.agents.scheduling.RequestUrgency
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.agents.values.SnmpWriteResult
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import java.util.concurrent.CompletableFuture

interface SnmpAgentClient {

    fun read(
        oids: List<Oid>,
        urgency: RequestUrgency = RequestUrgency.INTERACTIVE,
    ): CompletableFuture<List<OidValue<SnmpResult>>>

    fun write(writes: List<Pair<Oid, Any?>>): CompletableFuture<List<OidValue<SnmpWriteResult>>>

    fun walk(roots: List<Oid>): CompletableFuture<List<OidValue<SnmpResult>>>

    fun readTable(
        columns: List<Oid>,
        lowerBoundIndex: Oid?,
        upperBoundIndex: Oid?,
    ): CompletableFuture<List<List<OidValue<SnmpResult>>>>
}
