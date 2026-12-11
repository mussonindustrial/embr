package com.mussonindustrial.embr.snmp.agents.writing

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.agents.objects.ObjectModel
import com.mussonindustrial.embr.snmp.agents.reading.PduPacker
import com.mussonindustrial.embr.snmp.agents.reading.SnmpBatchPolicy
import com.mussonindustrial.embr.snmp.agents.reading.SnmpBatchSender
import com.mussonindustrial.embr.snmp.agents.reading.SnmpReader
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestOutcome
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentChannel
import com.mussonindustrial.embr.snmp.agents.values.SnmpDataType
import com.mussonindustrial.embr.snmp.agents.values.SnmpError
import com.mussonindustrial.embr.snmp.agents.values.SnmpWriteResult
import com.mussonindustrial.embr.snmp.model.BasicOidValue
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.util.allOf
import com.mussonindustrial.embr.snmp.util.completed
import com.mussonindustrial.embr.snmp.util.toOid
import com.mussonindustrial.embr.snmp.util.toSnmp4j
import com.mussonindustrial.embr.snmp.util.toVariable
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.Target
import org.snmp4j.smi.Address
import org.snmp4j.smi.VariableBinding

internal class SnmpWriter(
    private val channel: SnmpAgentChannel,
    private val model: ObjectModel,
    private val reader: SnmpReader,
    private val packer: PduPacker,
    logger: LoggerEx,
) : SnmpBatchPolicy<VariableBinding, SnmpWriteResult, Target<Address>> {

    private val batches = SnmpBatchSender(this)

    private val logger = logger.createSubLogger(SnmpWriter::class.java)

    fun set(writes: List<Pair<Oid, Any?>>): CompletableFuture<List<OidValue<SnmpWriteResult>>> {
        val target =
            channel.writeTarget
                ?: return completed(
                    writes.map { (oid, _) -> BasicOidValue(oid, SnmpWriteResult.NoWriteCommunity) },
                )

        return resolveDataTypes(writes).thenCompose { dataTypes ->
            val conversions =
                writes.zip(dataTypes) { (oid, value), type -> convert(oid, value, type) }
            setAll(conversions.mapNotNull { it.binding }, target).thenApply { statuses ->
                conversions.map { BasicOidValue(it.oid, it.failure ?: statuses.getValue(it.oid)) }
            }
        }
    }

    override fun sendBatch(
        items: List<VariableBinding>,
        options: Target<Address>,
        isTentative: Boolean,
    ): CompletableFuture<RequestOutcome> {
        val request = createSetPdu(options).apply { items.forEach { add(it) } }
        return channel.send(request, options, RequestPriority.INTERACTIVE, isTentative)
    }

    override fun resultsOf(
        items: List<VariableBinding>,
        response: PDU,
    ): List<Pair<VariableBinding, SnmpWriteResult>> = items.map { it to SnmpWriteResult.Written }

    override fun failuresOf(
        items: List<VariableBinding>,
        error: SnmpError?,
    ): List<Pair<VariableBinding, SnmpWriteResult>> {
        val result = error?.let { SnmpWriteResult.Rejected(it) } ?: SnmpWriteResult.NoResponse
        return items.map { it to result }
    }

    override fun mayRetryWithout(error: SnmpError): Boolean = error.isRejectedBeforeApplying

    override fun isFailure(result: SnmpWriteResult): Boolean = result != SnmpWriteResult.Written

    override fun onCulprit(item: VariableBinding, result: SnmpWriteResult) {
        logger.warn("SET of ${item.oid} failed: $result")
    }

    private fun setAll(
        bindings: List<VariableBinding>,
        target: Target<Address>,
    ): CompletableFuture<Map<Oid, SnmpWriteResult>> =
        packer
            .pack(bindings, createSetPdu(target).berLength) { PduPacker.BindingSize.of(it) }
            .map { batches.execute(it, target) }
            .allOf()
            .thenApply { results ->
                results.flatten().associate { (binding, result) -> binding.oid.toOid() to result }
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
            Conversion(oid, null, SnmpWriteResult.InvalidValue(dataType))
        }

    private fun resolveDataTypes(
        writes: List<Pair<Oid, Any?>>,
    ): CompletableFuture<List<SnmpDataType>> =
        learnUnknownDataTypes(writes.map { (oid, _) -> oid }).thenApply {
            writes.map { (oid, value) -> dataTypeFor(oid, value) }
        }

    private fun learnUnknownDataTypes(oids: List<Oid>): CompletableFuture<Unit> {
        val unknownOids = oids.filter { model.describe(it) == null }
        if (unknownOids.isEmpty()) return completed(Unit)
        return reader.get(unknownOids).thenApply {}
    }

    private fun dataTypeFor(oid: Oid, value: Any?): SnmpDataType =
        model.describe(oid)?.dataType ?: model.siblingDataType(oid) ?: SnmpDataType.inferFrom(value)

    private fun createSetPdu(target: Target<Address>): PDU = channel.createSetPdu(target)

    private class Conversion(
        val oid: Oid,
        val binding: VariableBinding?,
        val failure: SnmpWriteResult?,
    )
}
