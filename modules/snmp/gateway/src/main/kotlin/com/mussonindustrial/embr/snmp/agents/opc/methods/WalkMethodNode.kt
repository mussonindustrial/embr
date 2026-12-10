package com.mussonindustrial.embr.snmp.agents.opc.methods

import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.model.asExtendedOid
import org.eclipse.milo.opcua.sdk.server.nodes.UaNodeContext
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant

class WalkMethodNode(
    context: UaNodeContext,
    nodeId: NodeId,
    private val device: SnmpAgentDevice,
) :
    SnmpAgentMethodNode(
        context,
        nodeId,
        "Walk",
        "Walk the SNMP tree starting at the given OID.",
        arrayOf(oidList("Roots", "A list of OIDs to walk.")),
        arrayOf(
            oidValues(
                "Result",
                ONE_DIMENSION,
                "A list of values discovered during the walk operation.",
            ),
        ),
    ) {

    override fun invoke(inputs: List<Variant>): Variant? {
        val roots = inputs.firstOrNull()?.value as? Array<*> ?: return null
        val values = device.client.walk(roots.map { (it as String).asExtendedOid() }).join()
        return Variant(values.map { it.encoded() }.toTypedArray())
    }
}
