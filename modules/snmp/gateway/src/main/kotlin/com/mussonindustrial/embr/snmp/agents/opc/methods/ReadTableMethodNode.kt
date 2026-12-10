package com.mussonindustrial.embr.snmp.agents.opc.methods

import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.model.asExtendedOid
import com.mussonindustrial.embr.snmp.model.nullOrExtendedOid
import org.eclipse.milo.opcua.sdk.server.nodes.UaNodeContext
import org.eclipse.milo.opcua.stack.core.types.builtin.Matrix
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant

class ReadTableMethodNode(
    context: UaNodeContext,
    nodeId: NodeId,
    private val device: SnmpAgentDevice,
) :
    SnmpAgentMethodNode(
        context,
        nodeId,
        "ReadTable",
        "Read from an SNMP table.",
        arrayOf(
            oidList("Columns", "A list of column OIDs that define the table structure."),
            oid("LowerBoundIndex", "The inclusive lower index bound for the table read."),
            oid("UpperBoundIndex", "The inclusive upper index bound for the table read."),
        ),
        arrayOf(
            oidValues(
                "Result",
                TWO_DIMENSIONS,
                "An array containing the table rows and columns derived from the SNMP response.",
            ),
        ),
    ) {

    override fun invoke(inputs: List<Variant>): Variant? {
        val columns = inputs.firstOrNull()?.value as? Array<*> ?: return null
        val rows =
            device.client
                .readTable(
                    columns.map { (it as String).asExtendedOid() },
                    inputs.optionalIndex(1),
                    inputs.optionalIndex(2),
                )
                .join()
        return Variant(
            Matrix(rows.map { row -> row.map { it.encoded() }.toTypedArray() }.toTypedArray()),
        )
    }

    private fun List<Variant>.optionalIndex(position: Int) =
        (getOrNull(position)?.value as? String)?.ifEmpty { null }.nullOrExtendedOid()
}
