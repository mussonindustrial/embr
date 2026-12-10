package com.mussonindustrial.embr.snmp.agents.requests.set

import com.mussonindustrial.embr.snmp.agents.channel.SnmpAgentChannel
import com.mussonindustrial.embr.snmp.agents.requests.BatchedRequest
import com.mussonindustrial.embr.snmp.agents.requests.BindingSize
import com.mussonindustrial.embr.snmp.agents.requests.get.SnmpReader
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.model.BasicOidValue
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.model.toSnmp4j
import com.mussonindustrial.embr.snmp.opc.SnmpErrorStatus
import com.mussonindustrial.embr.snmp.opc.types.SnmpDataType
import com.mussonindustrial.embr.snmp.util.allOf
import com.mussonindustrial.embr.snmp.util.completed
import java.util.concurrent.CompletableFuture
import org.eclipse.milo.opcua.stack.core.StatusCodes
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode
import org.snmp4j.PDU
import org.snmp4j.Target
import org.snmp4j.smi.Address
import org.snmp4j.smi.VariableBinding

class SnmpWriter(channel: SnmpAgentChannel, reader: SnmpReader) :
    BatchedRequest<VariableBinding, StatusCode, Target<Address>>(channel) {

    private val logger = channel.logger.createSubLogger(SnmpWriter::class.java)
    private val typeResolver = WriteTypeResolver(channel.model, reader)

    fun set(writes: List<Pair<Oid, Any?>>): CompletableFuture<List<OidValue<StatusCode>>> {
        val target =
            channel.session.writeTarget
                ?: return completed(
                    writes.map { (oid, _) ->
                        BasicOidValue(oid, StatusCode(StatusCodes.Bad_WriteNotSupported))
                    },
                )

        return typeResolver.resolve(writes).thenCompose { dataTypes ->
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
    ): CompletableFuture<PDU?> {
        val request = createSetPdu(options).apply { items.forEach { add(it) } }
        return channel.send(request, options, RequestPriority.INTERACTIVE)
    }

    override fun answered(
        items: List<VariableBinding>,
        response: PDU,
    ): List<Pair<VariableBinding, StatusCode>> = items.map { it to StatusCode.GOOD }

    override fun failed(
        items: List<VariableBinding>,
        errorStatus: Int?,
    ): List<Pair<VariableBinding, StatusCode>> {
        val status =
            errorStatus?.let { SnmpErrorStatus.toStatusCode(it) }
                ?: StatusCode(StatusCodes.Bad_CommunicationError)
        return items.map { it to status }
    }

    override fun mayRetryWithout(errorStatus: Int): Boolean =
        SnmpErrorStatus.isRejectedBeforeApplying(errorStatus)

    override fun onRejected(item: VariableBinding, response: PDU) {
        logger.warn("SET of ${item.oid} failed: ${response.errorStatusText}")
    }

    private fun setAll(
        bindings: List<VariableBinding>,
        target: Target<Address>,
    ): CompletableFuture<Map<String, StatusCode>> =
        packer
            .pack(bindings, createSetPdu(target).berLength) { BindingSize.of(it) }
            .map { execute(it, target) }
            .allOf()
            .thenApply { results ->
                results.flatten().associate { (binding, status) ->
                    binding.oid.toDottedString() to status
                }
            }

    private fun convert(oid: Oid, value: Any?, dataType: SnmpDataType): Conversion =
        try {
            Conversion(oid, VariableBinding(oid.toSnmp4j(), dataType.toVariable(value)), null)
        } catch (e: RuntimeException) {
            logger.warn("SET of $oid failed: cannot convert '$value' to $dataType.", e)
            Conversion(oid, null, StatusCode(StatusCodes.Bad_TypeMismatch))
        }

    private fun createSetPdu(target: Target<Address>): PDU =
        channel.session.createPdu(target, PDU.SET)

    private class Conversion(
        val oid: Oid,
        val binding: VariableBinding?,
        val failure: StatusCode?,
    ) {
        val key: String
            get() = oid.numeric
    }
}
