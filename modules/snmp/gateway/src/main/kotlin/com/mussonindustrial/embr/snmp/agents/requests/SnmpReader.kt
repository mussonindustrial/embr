package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.OidFailedAlone
import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.OidMissingAlone
import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.QuarantinedOidAnswered
import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.ResponseTooBig
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestOutcome
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestUrgency
import com.mussonindustrial.embr.snmp.model.BasicOidValue
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.util.allOf
import com.mussonindustrial.embr.snmp.util.completed
import com.mussonindustrial.embr.snmp.util.toResult
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU

class SnmpReader(client: SnmpAgentClient) :
    BatchedRequestSender<Oid, SnmpResult, RequestUrgency>(client) {

    private val quarantine = client.quarantine
    private val columns = ColumnReader(client)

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
        val (runs, singles) =
            if (client.profile.supportsGetBulk) TableRun.split(batched)
            else emptyList<TableRun>() to batched
        return (pack(singles).map { readBatch(it, urgency) } +
                runs.map { readRun(it, urgency) } +
                isolated.map { retryHeld(it, urgency) })
            .allOf()
            .thenApply { answered ->
                val results = answered.flatten().toMap() + held
                oids.map { BasicOidValue(it, results.getValue(it)) }
            }
    }

    private fun readRun(
        run: TableRun,
        urgency: RequestUrgency,
    ): CompletableFuture<List<Pair<Oid, SnmpResult>>> =
        columns.read(run, urgency).thenCompose { result ->
            result.resolved.forEach { (oid, value) -> observeIfMissing(oid, value) }
            TableRun.oneRowPerTable(result.unresolved)
                .flatMap { pack(it) }
                .map { readBatch(it, urgency) }
                .allOf()
                .thenApply { result.resolved + it.flatten() }
        }

    private fun pack(oids: List<Oid>): List<List<Oid>> =
        packer.pack(oids, emptyGetPduSize(), packer::sizeOf)

    private fun readBatch(
        batch: List<Oid>,
        urgency: RequestUrgency,
    ): CompletableFuture<List<Pair<Oid, SnmpResult>>> =
        execute(batch, urgency).thenCompose { results ->
            if (batch.size == 1) {
                results.forEach { (oid, result) -> observeIfMissing(oid, result) }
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
        execute(listOf(oid), urgency, isTentative = true).thenApply { results ->
            observeIfMissing(oid, results.single().second)
            results
        }

    private fun retryHeld(
        oid: Oid,
        urgency: RequestUrgency,
    ): CompletableFuture<List<Pair<Oid, SnmpResult>>> =
        execute(listOf(oid), urgency, isTentative = true).thenApply { results ->
            val result = results.single().second
            client.adaptation.observe(
                when {
                    result == SnmpResult.NotFound -> OidMissingAlone(oid)
                    isFailure(result) -> OidFailedAlone(oid, result)
                    else -> QuarantinedOidAnswered(oid)
                },
            )
            results
        }

    private fun observeIfMissing(oid: Oid, result: SnmpResult) {
        if (result == SnmpResult.NotFound) client.adaptation.observe(OidMissingAlone(oid))
    }

    override val isolatesFailures = true

    override fun send(
        items: List<Oid>,
        options: RequestUrgency,
        isTentative: Boolean,
    ): CompletableFuture<RequestOutcome> {
        val request = client.createReadPdu(PDU.GET, items)
        return client.send(request, client.readTarget, options, isTentative, isMergeable = true)
    }

    override fun answered(items: List<Oid>, response: PDU): List<Pair<Oid, SnmpResult>> {
        val bindings = response.variableBindings
        return items.mapIndexed { index, oid ->
            val binding = bindings.getOrNull(index)
            oid to (binding?.variable?.toResult() ?: SnmpResult.NoResponse)
        }
    }

    override fun failed(items: List<Oid>, error: SnmpError?): List<Pair<Oid, SnmpResult>> {
        val result = error?.let { SnmpResult.AgentError(it) } ?: SnmpResult.NoResponse
        return items.map { it to result }
    }

    override fun onTooBig(items: List<Oid>) {
        val estimate = packer.estimatedResponseSize(items.map(packer::sizeOf), emptyGetPduSize())
        client.adaptation.observe(ResponseTooBig(estimate, items.size))
    }

    override fun isFailure(result: SnmpResult): Boolean =
        result is SnmpResult.NoResponse || result is SnmpResult.AgentError

    override fun onCulprit(item: Oid, result: SnmpResult) =
        client.adaptation.observe(OidFailedAlone(item, result))

    private fun emptyGetPduSize(): Int = createGetPdu().berLength

    private fun createGetPdu(): PDU = client.createReadPdu(PDU.GET)
}
