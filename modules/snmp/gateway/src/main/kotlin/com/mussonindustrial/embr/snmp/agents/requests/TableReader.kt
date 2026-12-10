package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.objects.SnmpResult
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.model.BasicOidValue
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.model.toOid
import com.mussonindustrial.embr.snmp.model.toSnmp4j
import com.mussonindustrial.embr.snmp.util.allOf
import com.mussonindustrial.embr.snmp.util.arcsAfter
import com.mussonindustrial.embr.snmp.util.extendedBy
import java.util.concurrent.CompletableFuture
import org.snmp4j.smi.Null
import org.snmp4j.smi.OID
import org.snmp4j.smi.Variable

class TableReader(private val walker: SubtreeWalker) {

    fun read(
        columns: List<Oid>,
        lowerBoundIndex: Oid?,
        upperBoundIndex: Oid?,
    ): CompletableFuture<List<List<OidValue<SnmpResult>>>> {
        val columnOids = columns.map { it.toSnmp4j() }
        return columnOids
            .map { walkColumn(it, lowerBoundIndex?.toSnmp4j()) }
            .allOf()
            .thenApply { cells ->
                val cellsByColumn = columnOids.zip(cells).toMap()
                rowIndexes(cells, upperBoundIndex?.toSnmp4j()).map { index ->
                    columnOids.map { column -> cell(column, index, cellsByColumn.getValue(column)) }
                }
            }
    }

    private fun walkColumn(
        column: OID,
        lowerBoundIndex: OID?,
    ): CompletableFuture<Map<OID, Variable>> {
        val startAfter = lowerBoundIndex?.let { column.extendedBy(it) } ?: column
        val request = SubtreeWalker.Request(column, RequestPriority.INTERACTIVE, startAfter)
        return walker.walk(request).thenApply { result ->
            result.leaves.associate { it.oid.arcsAfter(column) to it.variable }
        }
    }

    private fun rowIndexes(cells: List<Map<OID, Variable>>, upperBoundIndex: OID?): List<OID> =
        cells
            .flatMap { it.keys }
            .toSortedSet()
            .filter { upperBoundIndex == null || it <= upperBoundIndex }

    private fun cell(column: OID, index: OID, cells: Map<OID, Variable>): OidValue<SnmpResult> {
        val variable = cells[index] ?: Null.noSuchInstance
        return BasicOidValue(column.extendedBy(index).toOid(), SnmpResult.Value(variable))
    }
}
