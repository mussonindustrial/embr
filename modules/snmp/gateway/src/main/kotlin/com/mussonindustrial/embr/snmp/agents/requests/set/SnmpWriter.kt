package com.mussonindustrial.embr.snmp.agents.requests.set

import com.mussonindustrial.embr.snmp.agents.channel.AgentChannel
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

class SnmpWriter(private val channel: AgentChannel, reader: SnmpReader) {

    private val logger = channel.logger.createSubLogger(SnmpWriter::class.java)
    private val typeResolver = WriteTypeResolver(channel.model, reader)
    private val planner = SetBatchPlanner(channel.profile)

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
                writes.zip(dataTypes) { (oid, value), type ->
                    convert(oid, value, type)
                }
            setAll(conversions.mapNotNull { it.binding }, target).thenApply { statuses ->
                conversions.map { BasicOidValue(it.oid, it.failure ?: statuses.getValue(it.key)) }
            }
        }
    }

    private fun setAll(
        bindings: List<VariableBinding>,
        target: Target<Address>,
    ): CompletableFuture<Map<String, StatusCode>> {
        val emptyPduSize = channel.session.createPdu(target, PDU.SET).berLength
        return planner
            .plan(bindings, emptyPduSize)
            .map { setBatch(it, target) }
            .allOf()
            .thenApply { it.flatten().toMap() }
    }

    private fun convert(oid: Oid, value: Any?, dataType: SnmpDataType): Conversion =
        try {
            Conversion(oid, VariableBinding(oid.toSnmp4j(), dataType.toVariable(value)), null)
        } catch (e: RuntimeException) {
            logger.warn("SET of $oid failed: cannot convert '$value' to $dataType.", e)
            Conversion(oid, null, StatusCode(StatusCodes.Bad_TypeMismatch))
        }

    private fun setBatch(bindings: List<VariableBinding>, target: Target<Address>): BatchStatuses {
        if (bindings.isEmpty()) return completed(emptyList())

        return send(bindings, target).thenCompose { response ->
            when {
                response == null ->
                    completed(bindings.withStatus(StatusCode(StatusCodes.Bad_CommunicationError)))
                response.errorStatus == PDU.noError ->
                    completed(bindings.withStatus(StatusCode.GOOD))
                response.errorStatus == PDU.tooBig && bindings.size > 1 ->
                    setHalves(bindings, target)
                response.isRejectionOf(bindings) -> setWithoutRejected(bindings, response, target)
                else ->
                    completed(
                        bindings.withStatus(SnmpErrorStatus.toStatusCode(response.errorStatus)),
                    )
            }
        }
    }

    private fun setHalves(bindings: List<VariableBinding>, target: Target<Address>): BatchStatuses {
        val firstHalfSize = (bindings.size + 1) / 2
        return listOf(
                setBatch(bindings.take(firstHalfSize), target),
                setBatch(bindings.drop(firstHalfSize), target),
            )
            .allOf()
            .thenApply { it.flatten() }
    }

    private fun setWithoutRejected(
        bindings: List<VariableBinding>,
        response: PDU,
        target: Target<Address>,
    ): BatchStatuses {
        val rejected = bindings[response.errorIndex - 1]
        logger.warn("SET of ${rejected.oid} failed: ${response.errorStatusText}")
        val status = SnmpErrorStatus.toStatusCode(response.errorStatus)
        return setBatch(bindings - rejected, target).thenApply {
            listOf(rejected.key to status) + it
        }
    }

    private fun PDU.isRejectionOf(bindings: List<VariableBinding>): Boolean =
        errorIndex in 1..bindings.size && SnmpErrorStatus.isRejectedBeforeApplying(errorStatus)

    private fun send(
        bindings: List<VariableBinding>,
        target: Target<Address>,
    ): CompletableFuture<PDU?> {
        val request =
            channel.session.createPdu(target, PDU.SET).apply { bindings.forEach { add(it) } }
        return channel.send(request, target, RequestPriority.INTERACTIVE)
    }

    private fun List<VariableBinding>.withStatus(status: StatusCode) = map { it.key to status }

    private val VariableBinding.key: String
        get() = oid.toDottedString()

    private class Conversion(
        val oid: Oid,
        val binding: VariableBinding?,
        val failure: StatusCode?,
    ) {
        val key: String
            get() = oid.numeric
    }
}

private typealias BatchStatuses = CompletableFuture<List<Pair<String, StatusCode>>>
