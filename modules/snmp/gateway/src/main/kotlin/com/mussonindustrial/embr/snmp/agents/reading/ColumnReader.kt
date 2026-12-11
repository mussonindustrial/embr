package com.mussonindustrial.embr.snmp.agents.reading

import com.mussonindustrial.embr.snmp.agents.capabilities.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestUrgency
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentChannel
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.util.completed
import com.mussonindustrial.embr.snmp.util.toOid
import com.mussonindustrial.embr.snmp.util.toResult
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.smi.SMIConstants
import org.snmp4j.smi.VariableBinding

class ColumnReader(
    private val channel: SnmpAgentChannel,
    private val profile: SnmpAgentProfile,
    private val packer: PduPacker,
) {

    fun read(run: TableRun, urgency: RequestUrgency): CompletableFuture<Result> {
        val walks = run.columns.map { (column, cells) -> ColumnWalk(column, cells) }
        return round(walks, urgency, MAX_ROUNDS).thenApply {
            Result(walks.flatMap { it.resolved() }, walks.flatMap { it.unresolved() })
        }
    }

    private fun round(
        walks: List<ColumnWalk>,
        urgency: RequestUrgency,
        roundsLeft: Int,
    ): CompletableFuture<Unit> {
        val active = walks.filter { it.end == null }.take(columnsPerRequest(walks))
        if (active.isEmpty() || roundsLeft == 0) return completed(Unit)
        val request =
            channel.createReadPdu(PDU.GETBULK, active.map { it.cursor }, repetitionsFor(active))
        return channel.send(request, channel.readTarget, urgency, isTentative = true).thenCompose {
            outcome ->
            val response = outcome.usableResponse ?: return@thenCompose completed(Unit)
            val cursors = active.map { it.cursor }
            response.variableBindings.forEachIndexed { position, binding ->
                active[position % active.size].accept(binding)
            }
            active.zip(cursors).forEach { (walk, before) -> walk.requireProgressFrom(before) }
            round(walks, urgency, roundsLeft - 1)
        }
    }

    private fun columnsPerRequest(walks: List<ColumnWalk>): Int {
        val fitting = profile.maxResponsePduSize / bindingSizeOf(walks)
        return fitting.coerceAtMost(profile.maxBindingsPerRequest).coerceAtLeast(1)
    }

    private fun repetitionsFor(active: List<ColumnWalk>): Int {
        val fitting = profile.maxResponsePduSize / (active.size * bindingSizeOf(active))
        return minOf(fitting, profile.maxBulkRepetitions, active.maxOf { it.remaining })
            .coerceAtLeast(1)
    }

    private fun bindingSizeOf(walks: List<ColumnWalk>): Int = walks.maxOf {
        packer.sizeOf(it.last).estimatedResponseSize
    }

    data class Result(val resolved: List<Pair<Oid, SnmpResult>>, val unresolved: List<Oid>)

    private enum class End {
        CLEAN,
        ANOMALY,
    }

    private class ColumnWalk(private val column: Oid, private val cells: List<Oid>) {

        private val wanted = cells.toSet()
        private val found = HashMap<Oid, SnmpResult>()

        val last: Oid = cells.last()

        var cursor: Oid = predecessorOf(cells.first())
            private set

        var end: End? = null
            private set

        val remaining: Int
            get() = cells.count { it > cursor }

        fun accept(binding: VariableBinding) {
            if (end != null) return
            val oid = binding.oid.toOid()
            end =
                when {
                    binding.variable.syntax == SMIConstants.EXCEPTION_END_OF_MIB_VIEW -> End.CLEAN
                    binding.isException || oid <= cursor -> End.ANOMALY
                    !oid.startsWith(column) || oid > last -> End.CLEAN
                    else -> null
                }
            if (end != null) return
            cursor = oid
            if (oid in wanted) found[oid] = binding.variable.toResult()
            if (oid == last) end = End.CLEAN
        }

        fun requireProgressFrom(before: Oid) {
            if (end == null && cursor <= before) end = End.ANOMALY
        }

        fun resolved(): List<Pair<Oid, SnmpResult>> =
            cells
                .filter { it in found || isProvenMissing(it) }
                .map {
                    it to (found[it] ?: SnmpResult.NotFound)
                }

        fun unresolved(): List<Oid> = cells.filter { it !in found && !isProvenMissing(it) }

        private fun isProvenMissing(cell: Oid): Boolean = end == End.CLEAN || cell < cursor

        private fun predecessorOf(cell: Oid): Oid {
            if (cell.index == 0) return cell.parent
            val arcs = cell.toIntArray()
            arcs[arcs.lastIndex] = cell.index - 1
            return Oid.of(arcs)
        }
    }

    private companion object {
        const val MAX_ROUNDS = 64
    }
}
