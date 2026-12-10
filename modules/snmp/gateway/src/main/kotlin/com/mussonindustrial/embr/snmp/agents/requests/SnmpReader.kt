package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.objects.SnmpResult
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.model.BasicOidValue
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.model.toSnmp4j
import com.mussonindustrial.embr.snmp.util.allOf
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.smi.VariableBinding

class SnmpReader(client: SnmpAgentClient) :
    BatchedRequest<Oid, SnmpResult, RequestPriority>(client) {

    private val logger = client.logger.createSubLogger(SnmpReader::class.java)

    fun get(
        oids: List<Oid>,
        priority: RequestPriority = RequestPriority.INTERACTIVE,
    ): CompletableFuture<List<OidValue<SnmpResult>>> =
        packer
            .pack(oids.distinct(), emptyGetPduSize()) { bindingSize(it) }
            .map { execute(it, priority) }
            .allOf()
            .thenApply { answered ->
                val results = answered.flatten().toMap()
                oids.map { BasicOidValue(it, results.getValue(it)) }
            }

    override fun send(items: List<Oid>, options: RequestPriority): CompletableFuture<PDU?> {
        val request = createGetPdu().apply { items.forEach { add(VariableBinding(it.toSnmp4j())) } }
        return client.send(
            request,
            client.readTarget,
            options,
            mayGoUnanswered = mayRetryUnanswered(items),
        )
    }

    override fun answered(items: List<Oid>, response: PDU): List<Pair<Oid, SnmpResult>> {
        val bindings = response.variableBindings
        return items.mapIndexed { index, oid ->
            val binding = bindings.getOrNull(index)
            oid to (binding?.let { SnmpResult.Value(it.variable) } ?: SnmpResult.NoResponse)
        }
    }

    override fun failed(items: List<Oid>, errorStatus: Int?): List<Pair<Oid, SnmpResult>> {
        val result = errorStatus?.let { SnmpResult.AgentError(it) } ?: SnmpResult.NoResponse
        return items.map { it to result }
    }

    override fun mayRetryUnanswered(items: List<Oid>): Boolean = items.size > 1

    override fun onTooBig(items: List<Oid>) {
        val estimate =
            packer.estimatedResponseSize(items.map { bindingSize(it) }, emptyGetPduSize())
        client.profile.rejectResponseSize(estimate)
        if (items.size == 1) {
            logger.warn("GET of ${items.single()} failed: the value is too large for the agent.")
        }
    }

    override fun onRejected(item: Oid, response: PDU) {
        logger.debug("GET failed at OID $item: ${response.errorStatusText}, retrying others.")
    }

    private fun bindingSize(oid: Oid): PduPacker.BindingSize =
        PduPacker.BindingSize.of(oid, client.model.describe(oid))

    private fun emptyGetPduSize(): Int = createGetPdu().berLength

    private fun createGetPdu(): PDU = client.createReadPdu(PDU.GET)
}
