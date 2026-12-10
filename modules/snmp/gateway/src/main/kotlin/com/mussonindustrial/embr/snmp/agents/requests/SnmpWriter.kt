package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.model.BasicOidValue
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.model.dataTypeOf
import com.mussonindustrial.embr.snmp.model.toSnmp4j
import com.mussonindustrial.embr.snmp.opc.SnmpErrorStatus
import com.mussonindustrial.embr.snmp.opc.types.SnmpDataType
import org.eclipse.milo.opcua.stack.core.StatusCodes
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode
import org.snmp4j.PDU
import org.snmp4j.Target
import org.snmp4j.smi.Address
import org.snmp4j.smi.Variable
import org.snmp4j.smi.VariableBinding

class SnmpWriter(private val device: SnmpAgentDevice) {

    private val context = device.context
    private val logger = context.logger.createSubLogger(SnmpWriter::class.java)

    fun set(writes: List<Pair<Oid, Any?>>): List<OidValue<StatusCode>> {
        val target =
            context.writeTarget
                ?: return writes.map { (oid, _) ->
                    BasicOidValue(oid, StatusCode(StatusCodes.Bad_WriteNotSupported))
                }

        learnUnknownDataTypes(writes.map { (oid, _) -> oid })
        return writes.map { (oid, value) -> BasicOidValue(oid, set(target, oid, value)) }
    }

    private fun learnUnknownDataTypes(oids: List<Oid>) {
        val unknownOids = oids.filter { device.model.dataTypeOf(it) == null }
        if (unknownOids.isNotEmpty()) device.read(unknownOids)
    }

    private fun set(target: Target<Address>, oid: Oid, value: Any?): StatusCode {
        val variable = toVariable(oid, value) ?: return StatusCode(StatusCodes.Bad_TypeMismatch)
        val request =
            context.pduFactory.createPDU(target).apply {
                type = PDU.SET
                add(VariableBinding(oid.toSnmp4j(), variable))
            }

        val response =
            send(request, target) ?: return StatusCode(StatusCodes.Bad_CommunicationError)
        if (response.errorStatus != PDU.noError) {
            logger.warn("SET of $oid failed: ${response.errorStatusText}")
        }
        return SnmpErrorStatus.toStatusCode(response.errorStatus)
    }

    private fun toVariable(oid: Oid, value: Any?): Variable? {
        val dataType = device.model.dataTypeOf(oid) ?: SnmpDataType.inferFrom(value)
        return try {
            dataType.toVariable(value)
        } catch (e: RuntimeException) {
            logger.warn("SET of $oid failed: cannot convert '$value' to $dataType.", e)
            null
        }
    }

    private fun send(request: PDU, target: Target<Address>): PDU? {
        return try {
            context.snmp.send(request, target).response.also {
                if (it == null) logger.warn("SET failed: no response.")
            }
        } catch (e: Exception) {
            logger.warn("SET failed with exception: ${e.message}", e)
            null
        }
    }
}
