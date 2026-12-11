package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestOutcome
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.model.BasicOidValue
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.opc.types.SnmpDataType
import com.mussonindustrial.embr.snmp.util.allOf
import com.mussonindustrial.embr.snmp.util.completed
import com.mussonindustrial.embr.snmp.util.toSnmp4j
import com.mussonindustrial.embr.snmp.util.toVariable
import java.util.concurrent.CompletableFuture
import org.eclipse.milo.opcua.stack.core.StatusCodes
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode
import org.snmp4j.PDU
import org.snmp4j.Target
import org.snmp4j.smi.Address
import org.snmp4j.smi.VariableBinding

class SnmpWriter(client: SnmpAgentClient, private val reader: SnmpReader) :
    BatchedRequestSender<VariableBinding, StatusCode, Target<Address>>(client) {

    private val logger = client.logger.createSubLogger(SnmpWriter::class.java)

    fun set(writes: List<Pair<Oid, Any?>>): CompletableFuture<List<OidValue<StatusCode>>> {
        val target =
            client.session.writeTarget
                ?: return completed(
                    writes.map { (oid, _) ->
                        BasicOidValue(oid, StatusCode(StatusCodes.Bad_WriteNotSupported))
                    },
                )

        return resolveDataTypes(writes).thenCompose { dataTypes ->
            val conversions =
                writes.zip(dataTypes) { (oid, value), type -> convert(oid, value, type) }
            setAll(conversions.mapNotNull { it.binding }, target).thenApply { statuses ->
                conversions.map { BasicOidValue(it.oid, it.failure ?: statuses.getValue(it.key)) }
            }
        }
    }

    override fun send(
        items: List<VariableBinding>,
        options: Target<Address>,
        isTentative: Boolean,
    ): CompletableFuture<RequestOutcome> {
        val request = createSetPdu(options).apply { items.forEach { add(it) } }
        return client.send(request, options, RequestPriority.INTERACTIVE, isTentative)
    }

    override fun answered(
        items: List<VariableBinding>,
        response: PDU,
    ): List<Pair<VariableBinding, StatusCode>> = items.map { it to StatusCode.GOOD }

    override fun failed(
        items: List<VariableBinding>,
        error: SnmpError?,
    ): List<Pair<VariableBinding, StatusCode>> {
        val status = error?.let { it.statusCode } ?: StatusCode(StatusCodes.Bad_CommunicationError)
        return items.map { it to status }
    }

    override fun mayRetryWithout(error: SnmpError): Boolean = error.isRejectedBeforeApplying

    override fun isFailure(result: StatusCode): Boolean = result.isBad

    override fun onCulprit(item: VariableBinding, result: StatusCode) {
        logger.warn("SET of ${item.oid} failed: $result")
    }

    private fun setAll(
        bindings: List<VariableBinding>,
        target: Target<Address>,
    ): CompletableFuture<Map<String, StatusCode>> =
        packer
            .pack(bindings, createSetPdu(target).berLength) { PduPacker.BindingSize.of(it) }
            .map { execute(it, target) }
            .allOf()
            .thenApply { results ->
                results.flatten().associate { (binding, status) ->
                    binding.oid.toDottedString() to status
                }
            }

    private fun convert(oid: Oid, value: Any?, dataType: SnmpDataType): Conversion =
        try {
            Conversion(
                oid,
                VariableBinding(oid.toSnmp4j(), dataType.valueOf(value).toVariable()),
                null,
            )
        } catch (e: RuntimeException) {
            logger.warn("SET of $oid failed: cannot convert '$value' to $dataType.", e)
            Conversion(oid, null, StatusCode(StatusCodes.Bad_TypeMismatch))
        }

    private fun resolveDataTypes(
        writes: List<Pair<Oid, Any?>>,
    ): CompletableFuture<List<SnmpDataType>> =
        learnUnknownDataTypes(writes.map { (oid, _) -> oid }).thenApply {
            writes.map { (oid, value) -> dataTypeFor(oid, value) }
        }

    private fun learnUnknownDataTypes(oids: List<Oid>): CompletableFuture<Unit> {
        val unknownOids = oids.filter { client.model.describe(it) == null }
        if (unknownOids.isEmpty()) return completed(Unit)
        return reader.get(unknownOids).thenApply { results ->
            results.forEach(client.model::observe)
        }
    }

    private fun dataTypeFor(oid: Oid, value: Any?): SnmpDataType =
        client.model.describe(oid)?.dataType
            ?: client.model.siblingDataType(oid)
            ?: SnmpDataType.inferFrom(value)

    private fun createSetPdu(target: Target<Address>): PDU =
        client.session.createPdu(target, PDU.SET)

    private class Conversion(
        val oid: Oid,
        val binding: VariableBinding?,
        val failure: StatusCode?,
    ) {
        val key: String
            get() = oid.numeric
    }
}
