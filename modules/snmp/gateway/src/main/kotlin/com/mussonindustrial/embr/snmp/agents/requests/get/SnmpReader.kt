package com.mussonindustrial.embr.snmp.agents.requests.get

import com.mussonindustrial.embr.snmp.agents.channel.AgentChannel
import com.mussonindustrial.embr.snmp.agents.objects.SnmpResult
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.model.BasicOidValue
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.model.toSnmp4j
import com.mussonindustrial.embr.snmp.util.allOf
import com.mussonindustrial.embr.snmp.util.completed
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.smi.VariableBinding

class SnmpReader(private val channel: AgentChannel) {

    private val logger = channel.logger.createSubLogger(SnmpReader::class.java)
    private val planner = GetBatchPlanner(channel.profile, channel.model)

    fun get(
        oids: List<Oid>,
        priority: RequestPriority = RequestPriority.INTERACTIVE,
    ): CompletableFuture<List<OidValue<SnmpResult>>> {
        val batches = planner.plan(oids.distinct(), emptyGetPduSize())
        return batches
            .map { getBatch(it, priority) }
            .allOf()
            .thenApply { answered ->
                val results = answered.flatten().toMap()
                oids.map { BasicOidValue(it, results.getValue(it)) }
            }
    }

    private fun getBatch(oids: List<Oid>, priority: RequestPriority): BatchResults {
        if (oids.isEmpty()) return completed(emptyList())

        return send(oids, priority).thenCompose { response ->
            when {
                response == null -> completed(oids.map { it to SnmpResult.NoResponse })
                response.errorStatus == PDU.noError -> completed(answeredValues(oids, response))
                response.errorStatus == PDU.tooBig -> getAfterResponseTooBig(oids, priority)
                response.errorIndex in 1..oids.size -> getWithoutFailedOid(oids, response, priority)
                else -> completed(oids.map { it to SnmpResult.AgentError(response.errorStatus) })
            }
        }
    }

    private fun answeredValues(oids: List<Oid>, response: PDU): List<Pair<Oid, SnmpResult>> {
        val bindings = response.variableBindings
        return oids.mapIndexed { index, oid ->
            val binding = bindings.getOrNull(index)
            oid to (binding?.let { SnmpResult.Value(it.variable) } ?: SnmpResult.NoResponse)
        }
    }

    private fun getAfterResponseTooBig(oids: List<Oid>, priority: RequestPriority): BatchResults {
        channel.profile.rejectResponseSize(planner.estimateResponseSize(oids, emptyGetPduSize()))
        if (oids.size == 1) {
            logger.warn("GET of ${oids.single()} failed: the value is too large for the agent.")
            return completed(listOf(oids.single() to SnmpResult.AgentError(PDU.tooBig)))
        }

        val firstHalfSize = (oids.size + 1) / 2
        return listOf(
                getBatch(oids.take(firstHalfSize), priority),
                getBatch(oids.drop(firstHalfSize), priority),
            )
            .allOf()
            .thenApply { it.flatten() }
    }

    private fun getWithoutFailedOid(
        oids: List<Oid>,
        response: PDU,
        priority: RequestPriority,
    ): BatchResults {
        val failedOid = oids[response.errorIndex - 1]
        logger.debug("GET failed at OID $failedOid: ${response.errorStatusText}, retrying others.")
        val failed = failedOid to SnmpResult.AgentError(response.errorStatus)
        return getBatch(oids - failedOid, priority).thenApply { listOf(failed) + it }
    }

    private fun send(oids: List<Oid>, priority: RequestPriority): CompletableFuture<PDU?> {
        val request = createGetPdu().apply { oids.forEach { add(VariableBinding(it.toSnmp4j())) } }
        return channel.send(request, channel.readTarget, priority)
    }

    private fun emptyGetPduSize(): Int = createGetPdu().berLength

    private fun createGetPdu(): PDU = channel.createReadPdu(PDU.GET)
}

private typealias BatchResults = CompletableFuture<List<Pair<Oid, SnmpResult>>>
