package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentContext
import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.model.BasicOidValue
import com.mussonindustrial.embr.snmp.model.ObjectModel
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.model.SnmpResult
import com.mussonindustrial.embr.snmp.model.toSnmp4j
import org.snmp4j.PDU
import org.snmp4j.smi.VariableBinding

class SnmpReader(
    private val context: SnmpAgentContext<*>,
    private val profile: SnmpAgentProfile,
    model: ObjectModel,
) {
    private val logger = context.logger.createSubLogger(SnmpReader::class.java)
    private val planner = GetBatchPlanner(profile, model)

    fun get(oids: List<Oid>): List<OidValue<SnmpResult>> {
        val results =
            planner.plan(oids.distinct(), emptyGetPduSize()).flatMap { getBatch(it) }.toMap()
        return oids.map { BasicOidValue(it, results.getValue(it)) }
    }

    private fun getBatch(oids: List<Oid>): List<Pair<Oid, SnmpResult>> {
        if (oids.isEmpty()) return emptyList()

        val response = send(oids) ?: return oids.map { it to SnmpResult.NoResponse }
        return when {
            response.errorStatus == PDU.noError -> answeredValues(oids, response)
            response.errorStatus == PDU.tooBig -> getAfterResponseTooBig(oids)
            response.errorIndex in 1..oids.size -> getWithoutFailedOid(oids, response)
            else -> oids.map { it to SnmpResult.AgentError(response.errorStatus) }
        }
    }

    private fun answeredValues(oids: List<Oid>, response: PDU): List<Pair<Oid, SnmpResult>> {
        val bindings = response.variableBindings
        return oids.mapIndexed { index, oid ->
            val binding = bindings.getOrNull(index)
            oid to (binding?.let { SnmpResult.Value(it.variable) } ?: SnmpResult.NoResponse)
        }
    }

    private fun getAfterResponseTooBig(oids: List<Oid>): List<Pair<Oid, SnmpResult>> {
        profile.rejectResponseSize(planner.estimateResponseSize(oids, emptyGetPduSize()))
        if (oids.size == 1) {
            logger.warn("GET of ${oids.single()} failed: the value is too large for the agent.")
            return listOf(oids.single() to SnmpResult.AgentError(PDU.tooBig))
        }

        val firstHalfSize = (oids.size + 1) / 2
        return getBatch(oids.take(firstHalfSize)) + getBatch(oids.drop(firstHalfSize))
    }

    private fun getWithoutFailedOid(oids: List<Oid>, response: PDU): List<Pair<Oid, SnmpResult>> {
        val failedOid = oids[response.errorIndex - 1]
        logger.debug("GET failed at OID $failedOid: ${response.errorStatusText}, retrying others.")
        val failed = failedOid to SnmpResult.AgentError(response.errorStatus)
        return listOf(failed) + getBatch(oids - failedOid)
    }

    private fun send(oids: List<Oid>): PDU? {
        val request = createGetPdu().apply { oids.forEach { add(VariableBinding(it.toSnmp4j())) } }
        return try {
            context.snmp.send(request, context.readTarget).response.also {
                if (it == null) logger.warn("GET failed: no response.")
            }
        } catch (e: Exception) {
            logger.warn("GET failed with exception: ${e.message}", e)
            null
        }
    }

    private fun emptyGetPduSize(): Int = createGetPdu().berLength

    private fun createGetPdu(): PDU =
        context.pduFactory.createPDU(context.readTarget).apply { type = PDU.GET }
}
