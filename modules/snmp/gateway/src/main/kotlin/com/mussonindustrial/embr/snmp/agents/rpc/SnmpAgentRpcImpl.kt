package com.mussonindustrial.embr.snmp.agents.rpc

import com.inductiveautomation.ignition.common.model.values.QualityCode
import com.inductiveautomation.ignition.common.project.ClientPermissionsConstants
import com.inductiveautomation.ignition.gateway.clientcomm.MutabilityMode
import com.inductiveautomation.ignition.gateway.rpc.RpcDelegate
import com.mussonindustrial.embr.snmp.SnmpGatewayContext
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.mibs.MibIndex
import com.mussonindustrial.embr.snmp.model.BasicQualifiedOidValue
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.model.QualifiedOidValue
import java.util.Date
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue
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
        return snmpAgent.read(oids.map { oidOf(it) }).join().map { it.toQualifiedValue() }
    }

    @RpcDelegate.RequiredMutabilityMode(value = MutabilityMode.READ_WRITE)
    override fun write(agent: String, oids: List<String>, values: List<Any?>): List<QualityCode> {
        val snmpAgent = requireAgent(agent)

        if (oids.size != values.size) {
            throw ValueError("Length of values does not match length of OIDs.")
        }

        return snmpAgent
            .write(oids.zip(values).map { (oid, value) -> oidOf(oid) to value })
            .join()
            .map { it.value.toQualityCode() }
    }

    @RpcDelegate.RequiredMutabilityMode(value = MutabilityMode.READ_ONLY)
    override fun walk(agent: String, oids: List<String>): List<QualifiedOidValue> {
        val snmpAgent = requireAgent(agent)
        return snmpAgent.walk(oids.map { oidOf(it) }).join().map { it.toQualifiedValue() }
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
                columns.map { oidOf(it) },
                lowerBoundIndex?.let { Oid.parse(it) },
                upperBoundIndex?.let { Oid.parse(it) },
            )
            .join()
            .map { results -> results.map { it.toQualifiedValue() } }
    }

    private fun oidOf(text: String): Oid =
        when (val resolution = context.mibs.index.resolve(text)) {
            is MibIndex.Resolution.Resolved -> resolution.oid
            is MibIndex.Resolution.Unknown -> throw IllegalArgumentException(resolution.reason)
            is MibIndex.Resolution.Ambiguous ->
                throw IllegalArgumentException(
                    "'${resolution.name}' is defined by ${resolution.candidates.joinToString()}; " +
                        "qualify it with its module.",
                )
        }

    private fun OidValue<DataValue>.toQualifiedValue(): QualifiedOidValue =
        BasicQualifiedOidValue(
            oid,
            value.value.value,
            value.statusCode.toQualityCode(),
            value.serverTime?.javaDate ?: Date(),
        )

    private fun StatusCode.toQualityCode(): QualityCode =
        if (isGood) QualityCode.Good else QualityCode.Bad
}
