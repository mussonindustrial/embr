package com.mussonindustrial.embr.snmp.agents.walking

import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.model.BasicOidValue
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.util.allOf
import java.util.concurrent.CompletableFuture

class TableReader(private val walker: SubtreeWalker) {

    fun read(
        columns: List<Oid>,
        lowerBoundIndex: Oid?,
        upperBoundIndex: Oid?,
    ): CompletableFuture<List<List<OidValue<SnmpResult>>>> =
        columns
            .map { walkColumn(it, lowerBoundIndex, upperBoundIndex) }
            .allOf()
            .thenApply { cells ->
                val cellsByColumn = columns.zip(cells).toMap()
                rowIndexes(cells).map { index ->
                    columns.map { column -> cell(column, index, cellsByColumn.getValue(column)) }
                }
            }

    private fun walkColumn(
        column: Oid,
        lowerBoundIndex: Oid?,
        upperBoundIndex: Oid?,
    ): CompletableFuture<Map<Oid, SnmpResult>> {
        val request =
            SubtreeWalker.Request(
                column,
                RequestPriority.INTERACTIVE,
                startAfter = lowerBoundIndex?.let { column.extendedBy(it) } ?: column,
                endAt = upperBoundIndex?.let { column.extendedBy(it) },
            )
        return walker.walk(request).thenApply { result ->
            result.leaves.associate { it.oid.arcsAfter(column) to it.value }
        }
    }

    private fun rowIndexes(cells: List<Map<Oid, SnmpResult>>): List<Oid> =
        cells.flatMap { it.keys }.toSortedSet().toList()

    private fun cell(column: Oid, index: Oid, cells: Map<Oid, SnmpResult>): OidValue<SnmpResult> =
        BasicOidValue(column.extendedBy(index), cells[index] ?: SnmpResult.NotFound)
}
