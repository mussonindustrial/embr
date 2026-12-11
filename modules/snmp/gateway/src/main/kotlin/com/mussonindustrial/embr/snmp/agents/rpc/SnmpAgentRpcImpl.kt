package com.mussonindustrial.embr.snmp.agents.rpc

import com.inductiveautomation.ignition.common.model.values.QualityCode
import com.inductiveautomation.ignition.common.project.ClientPermissionsConstants
import com.inductiveautomation.ignition.gateway.clientcomm.MutabilityMode
import com.inductiveautomation.ignition.gateway.rpc.RpcDelegate
import com.mussonindustrial.embr.snmp.SnmpGatewayContext
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.model.BasicQualifiedOidValue
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.model.QualifiedOidValue
import com.mussonindustrial.embr.snmp.opc.types.toDataValue
import com.mussonindustrial.embr.snmp.opc.types.toStatusCode
import java.util.Date
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode
import org.python.core.Py.ValueError

@RpcDelegate.RunsOnClient(clientPermissionId = ClientPermissionsConstants.UNRESTRICTED)
class SnmpAgentRpcImpl(val context: SnmpGatewayContext) : SnmpAgentRpc {

    private fun requireAgent(name: String): SnmpAgentClient =
        context.agentRegistry.get(name)?.client
            ?: throw IllegalArgumentException("SNMP agent '$name' not found.")

    @RpcDelegate.RequiredMutabilityMode(value = MutabilityMode.READ_ONLY)
    override fun read(agent: String, oids: List<String>): List<QualifiedOidValue> {
        val snmpAgent = requireAgent(agent)
        return snmpAgent.read(oids.map { Oid.parse(it) }).join().map { it.toQualifiedValue() }
    }

    @RpcDelegate.RequiredMutabilityMode(value = MutabilityMode.READ_WRITE)
    override fun write(agent: String, oids: List<String>, values: List<Any?>): List<QualityCode> {
        val snmpAgent = requireAgent(agent)

        if (oids.size != values.size) {
            throw ValueError("Length of values does not match length of OIDs.")
        }

        return snmpAgent
            .write(oids.zip(values).map { (oid, value) -> Oid.parse(oid) to value })
            .join()
            .map { it.value.toStatusCode().toQualityCode() }
    }

    @RpcDelegate.RequiredMutabilityMode(value = MutabilityMode.READ_ONLY)
    override fun walk(agent: String, oids: List<String>): List<QualifiedOidValue> {
        val snmpAgent = requireAgent(agent)
        return snmpAgent.walk(oids.map { Oid.parse(it) }).join().map { it.toQualifiedValue() }
    }

    @RpcDelegate.RequiredMutabilityMode(value = MutabilityMode.READ_ONLY)
    override fun readTable(
        agent: String,
        columns: List<String>,
        lowerBoundIndex: String?,
        upperBoundIndex: String?,
    ): List<List<QualifiedOidValue>> {
        val snmpAgent = requireAgent(agent)
        return snmpAgent
            .readTable(
                columns.map { Oid.parse(it) },
                lowerBoundIndex?.let { Oid.parse(it) },
                upperBoundIndex?.let { Oid.parse(it) },
            )
            .join()
            .map { results -> results.map { it.toQualifiedValue() } }
    }

    private fun OidValue<SnmpResult>.toQualifiedValue(): QualifiedOidValue {
        val dataValue = value.toDataValue()
        return BasicQualifiedOidValue(
            oid,
            dataValue.value.value,
            dataValue.statusCode.toQualityCode(),
            dataValue.serverTime?.javaDate ?: Date(),
        )
    }

    private fun StatusCode.toQualityCode(): QualityCode =
        if (isGood) QualityCode.Good else QualityCode.Bad
}
