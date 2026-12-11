package com.mussonindustrial.embr.snmp.agents.reading

import com.mussonindustrial.embr.snmp.agents.capabilities.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.BatchUnansweredWhereSinglesAnswered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.OidAnsweredAlone
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.OidFailedAlone
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.OidMissingAlone
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ResponseTooBig
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ValuesRead
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEventBus
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestOutcome
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestUrgency
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentChannel
import com.mussonindustrial.embr.snmp.agents.values.SnmpError
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.model.BasicOidValue
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.util.allOf
import com.mussonindustrial.embr.snmp.util.completed
import com.mussonindustrial.embr.snmp.util.toResult
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU

internal class SnmpReader(
    private val channel: SnmpAgentChannel,
    private val events: SnmpAgentEventBus,
    private val profile: SnmpAgentProfile,
    private val quarantine: OidQuarantine,
    private val packer: PduPacker,
) : SnmpBatchPolicy<Oid, SnmpResult, RequestUrgency> {

    private val batches = SnmpBatchSender(this)

    private val columns = ColumnReader(channel, profile, packer)

    fun get(
        oids: List<Oid>,
        urgency: RequestUrgency = RequestUrgency.INTERACTIVE,
    ): CompletableFuture<List<OidValue<SnmpResult>>> {
        val distinct = oids.distinct()
        val held = distinct.mapNotNull { oid -> quarantine.heldResult(oid)?.let { oid to it } }
        val (isolated, batched) =
            (distinct - held.map { it.first }.toSet()).partition {
                quarantine.isQuarantined(it)
            }
        val (runs, singles) = TableRun.split(batched)
        return (pack(singles).map { readBatch(it, urgency) } +
                runs.map { readRun(it, urgency) } +
                isolated.map { retryHeld(it, urgency) })
            .allOf()
            .thenApply { answered ->
                val results = answered.flatten().toMap() + held
                oids.map { BasicOidValue(it, results.getValue(it)) }.also { publishRead(it) }
            }
    }

    private fun readRun(
        run: TableRun,
        urgency: RequestUrgency,
    ): CompletableFuture<List<Pair<Oid, SnmpResult>>> {
        if (!profile.supportsGetBulk) return readRowByRow(run.columns.values.flatten(), urgency)
        return columns.read(run, urgency).thenCompose { result ->
            result.resolved.forEach { (oid, value) -> publishIfMissing(oid, value) }
            readRowByRow(result.unresolved, urgency).thenApply { result.resolved + it }
        }
    }

    private fun readRowByRow(
        cells: List<Oid>,
        urgency: RequestUrgency,
    ): CompletableFuture<List<Pair<Oid, SnmpResult>>> =
        TableRun.oneRowPerTable(cells)
            .flatMap { pack(it) }
            .map { readBatch(it, urgency) }
            .allOf()
            .thenApply { it.flatten() }

    private fun pack(oids: List<Oid>): List<List<Oid>> =
        packer.pack(oids, emptyGetPduSize(), packer::sizeOf)

    private fun readBatch(
        batch: List<Oid>,
        urgency: RequestUrgency,
    ): CompletableFuture<List<Pair<Oid, SnmpResult>>> =
        batches.execute(batch, urgency).thenCompose { results ->
            if (batch.size == 1) {
                results.forEach { (oid, result) -> publishIfMissing(oid, result) }
                return@thenCompose completed(results)
            }
            val missing = results.filter { it.second == SnmpResult.NotFound }.map { it.first }
            missing
                .map { confirmMissing(it, urgency) }
                .allOf()
                .thenApply { confirmations ->
                    val confirmed = confirmations.flatten().toMap()
                    results.map { (oid, result) -> oid to (confirmed[oid] ?: result) }
                }
        }

    private fun confirmMissing(
        oid: Oid,
        urgency: RequestUrgency,
    ): CompletableFuture<List<Pair<Oid, SnmpResult>>> =
        batches.execute(listOf(oid), urgency, isTentative = true).thenApply { results ->
            publishIfMissing(oid, results.single().second)
            results
        }

    private fun retryHeld(
        oid: Oid,
        urgency: RequestUrgency,
    ): CompletableFuture<List<Pair<Oid, SnmpResult>>> =
        batches.execute(listOf(oid), urgency, isTentative = true).thenApply { results ->
            val result = results.single().second
            events.publish(
                when {
                    result == SnmpResult.NotFound -> OidMissingAlone(oid)
                    isFailure(result) -> OidFailedAlone(oid, result)
                    else -> OidAnsweredAlone(oid)
                },
            )
            results
        }

    private fun publishIfMissing(oid: Oid, result: SnmpResult) {
        if (result == SnmpResult.NotFound) events.publish(OidMissingAlone(oid))
    }

    override val isolatesFailures = true

    private fun publishRead(values: List<OidValue<SnmpResult>>) = events.publish(ValuesRead(values))

    override fun sendBatch(
        items: List<Oid>,
        options: RequestUrgency,
        isTentative: Boolean,
    ): CompletableFuture<RequestOutcome> {
        val request = channel.createReadPdu(PDU.GET, items)
        return channel.send(request, channel.readTarget, options, isTentative, isMergeable = true)
    }

    override fun resultsOf(items: List<Oid>, response: PDU): List<Pair<Oid, SnmpResult>> {
        val bindings = response.variableBindings
        return items.mapIndexed { index, oid ->
            val binding = bindings.getOrNull(index)
            oid to (binding?.variable?.toResult() ?: SnmpResult.NoResponse)
        }
    }

    override fun failuresOf(items: List<Oid>, error: SnmpError?): List<Pair<Oid, SnmpResult>> {
        val result = error?.let { SnmpResult.AgentError(it) } ?: SnmpResult.NoResponse
        return items.map { it to result }
    }

    override fun onTooBig(items: List<Oid>) {
        val estimate = packer.estimatedResponseSize(items.map(packer::sizeOf), emptyGetPduSize())
        events.publish(ResponseTooBig(estimate, items.size))
    }

    override fun onOnlySinglesAnswered(items: List<Oid>) {
        val estimate = packer.estimatedResponseSize(items.map(packer::sizeOf), emptyGetPduSize())
        events.publish(BatchUnansweredWhereSinglesAnswered(estimate, items.size))
    }

    override fun isFailure(result: SnmpResult): Boolean =
        result is SnmpResult.NoResponse || result is SnmpResult.AgentError

    override fun onCulprit(item: Oid, result: SnmpResult) =
        events.publish(OidFailedAlone(item, result))

    private fun emptyGetPduSize(): Int = createGetPdu().berLength

    private fun createGetPdu(): PDU = channel.createReadPdu(PDU.GET)
}
