package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.model.Oid

data class TableRun(val columns: Map<Oid, List<Oid>>) {

    companion object {
        private const val ENTRY_TO_INSTANCE_ARCS = 2
        private const val SCALAR_INSTANCE = 0

        fun split(oids: List<Oid>): Pair<List<TableRun>, List<Oid>> {
            val (cells, scalars) = oids.partition { it.isTableCell() }
            val byEntry = cells.groupBy { it.entry() }
            val (multiRow, singleRow) =
                byEntry.values.partition { cellsOf ->
                    cellsOf.map { it.index }.distinct().size > 1
                }
            val runs = multiRow.map { cellsOf ->
                TableRun(cellsOf.groupBy { it.parent }.mapValues { (_, column) -> column.sorted() })
            }
            return runs to scalars + singleRow.flatten()
        }

        fun oneRowPerTable(cells: List<Oid>): List<List<Oid>> {
            val rowsByTable =
                cells
                    .groupBy { it.entry() }
                    .values
                    .map { table ->
                        table.groupBy { it.index }.values.toList()
                    }
            val depth = rowsByTable.maxOfOrNull { it.size } ?: 0
            return (0 until depth).map { row ->
                rowsByTable.flatMap { it.getOrNull(row).orEmpty() }
            }
        }

        private fun Oid.isTableCell(): Boolean =
            size > ENTRY_TO_INSTANCE_ARCS && index != SCALAR_INSTANCE

        private fun Oid.entry(): Oid = parent.parent
    }
}
