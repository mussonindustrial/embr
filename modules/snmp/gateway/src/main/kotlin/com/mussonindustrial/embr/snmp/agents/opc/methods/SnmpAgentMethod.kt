package com.mussonindustrial.embr.snmp.agents.opc.methods

import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.opc.SnmpNodeIds
import org.eclipse.milo.opcua.sdk.core.ValueRank
import org.eclipse.milo.opcua.stack.core.NodeIds
import org.eclipse.milo.opcua.stack.core.types.builtin.ExtensionObject
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText
import org.eclipse.milo.opcua.stack.core.types.builtin.Matrix
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UInteger
import org.eclipse.milo.opcua.stack.core.types.structured.Argument

enum class SnmpAgentMethod(
    val browseName: String,
    val description: String,
    val inputs: () -> Array<Argument>,
    val outputs: () -> Array<Argument>,
    val invoke:
        (SnmpAgentDevice, List<Variant>, (OidValue<SnmpResult>) -> ExtensionObject) -> Variant?,
) {
    READ_TABLE(
        "ReadTable",
        "Read from an SNMP table.",
        {
            arrayOf(
                oidList("Columns", "A list of column OIDs that define the table structure."),
                oid("LowerBoundIndex", "The inclusive lower index bound for the table read."),
                oid("UpperBoundIndex", "The inclusive upper index bound for the table read."),
            )
        },
        {
            arrayOf(
                oidValues(
                    "Result",
                    TWO_DIMENSIONS,
                    "An array containing the table rows and columns derived from the SNMP response.",
                ),
            )
        },
        { device, inputs, encode ->
            (inputs.firstOrNull()?.value as? Array<*>)?.let { columns ->
                val rows =
                    device.client
                        .readTable(
                            columns.map { Oid.parse(it as String) },
                            inputs.optionalIndex(1),
                            inputs.optionalIndex(2),
                        )
                        .join()
                Variant(
                    Matrix(rows.map { row -> row.map(encode).toTypedArray() }.toTypedArray()),
                )
            }
        },
    ),
    WALK(
        "Walk",
        "Walk the SNMP tree starting at the given OID.",
        { arrayOf(oidList("Roots", "A list of OIDs to walk.")) },
        {
            arrayOf(
                oidValues(
                    "Result",
                    ONE_DIMENSION,
                    "A list of values discovered during the walk operation.",
                ),
            )
        },
        { device, inputs, encode ->
            (inputs.firstOrNull()?.value as? Array<*>)?.let { roots ->
                val values = device.client.walk(roots.map { Oid.parse(it as String) }).join()
                Variant(values.map(encode).toTypedArray())
            }
        },
    ),
}

private const val SCALAR = 0
private const val ONE_DIMENSION = 1
private const val TWO_DIMENSIONS = 2

private fun oidList(name: String, description: String) =
    argument(name, NodeIds.String, ONE_DIMENSION, description)

private fun oid(name: String, description: String) =
    argument(name, NodeIds.String, SCALAR, description)

private fun oidValues(name: String, dimensions: Int, description: String) =
    argument(name, SnmpNodeIds.OID_VALUE, dimensions, description)

private fun argument(name: String, dataType: NodeId, dimensions: Int, description: String) =
    Argument(
        name,
        dataType,
        if (dimensions == SCALAR) ValueRank.Scalar.value else dimensions,
        if (dimensions == SCALAR) null else Array(dimensions) { UInteger.MIN },
        LocalizedText.english(description),
    )

private fun List<Variant>.optionalIndex(position: Int) =
    (getOrNull(position)?.value as? String)?.ifEmpty { null }?.let { Oid.parse(it) }
