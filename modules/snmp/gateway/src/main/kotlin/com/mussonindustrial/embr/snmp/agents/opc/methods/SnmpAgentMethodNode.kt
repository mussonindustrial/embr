package com.mussonindustrial.embr.snmp.agents.opc.methods

import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.opc.SnmpNamespace
import com.mussonindustrial.embr.snmp.opc.types.OidValueType
import org.eclipse.milo.opcua.sdk.core.ValueRank
import org.eclipse.milo.opcua.sdk.server.methods.MethodInvocationHandler
import org.eclipse.milo.opcua.sdk.server.nodes.UaMethodNode
import org.eclipse.milo.opcua.sdk.server.nodes.UaNodeContext
import org.eclipse.milo.opcua.stack.core.NodeIds
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue
import org.eclipse.milo.opcua.stack.core.types.builtin.DiagnosticInfo
import org.eclipse.milo.opcua.stack.core.types.builtin.ExtensionObject
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.QualifiedName
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UInteger
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned.uint
import org.eclipse.milo.opcua.stack.core.types.structured.Argument
import org.eclipse.milo.opcua.stack.core.types.structured.CallMethodResult

abstract class SnmpAgentMethodNode(
    context: UaNodeContext,
    nodeId: NodeId,
    name: String,
    description: String,
    inputs: Array<Argument>,
    outputs: Array<Argument>,
) :
    UaMethodNode(
        context,
        nodeId,
        QualifiedName.parse(name),
        LocalizedText.english(name),
        LocalizedText.english(description),
        uint(0),
        uint(0),
        true,
        true,
    ) {

    private val encodingContext = context.server.staticEncodingContext

    init {
        inputArguments = inputs
        outputArguments = outputs
        invocationHandler = MethodInvocationHandler { _, request ->
            respondTo(request.inputArguments.orEmpty().toList())
        }
    }

    protected abstract fun invoke(inputs: List<Variant>): Variant?

    protected fun OidValue<DataValue>.encoded(): ExtensionObject =
        ExtensionObject.encode(encodingContext, OidValueType(oid.numeric, value.value.value))

    private fun respondTo(inputs: List<Variant>): CallMethodResult {
        val output = invoke(inputs) ?: return result(StatusCode.BAD, emptyArray())
        return result(StatusCode.GOOD, arrayOf(output))
    }

    private fun result(status: StatusCode, outputs: Array<Variant>) =
        CallMethodResult(
            status,
            arrayOfNulls<StatusCode>(0),
            arrayOfNulls<DiagnosticInfo>(0),
            outputs,
        )

    protected companion object {
        fun oidList(name: String, description: String) =
            argument(name, NodeIds.String, ONE_DIMENSION, description)

        fun oid(name: String, description: String) =
            argument(name, NodeIds.String, SCALAR, description)

        fun oidValues(name: String, dimensions: Int, description: String) =
            argument(name, SnmpNamespace.NodesIds.OidValue, dimensions, description)

        private fun argument(
            name: String,
            dataType: NodeId,
            dimensions: Int,
            description: String,
        ): Argument =
            Argument(
                name,
                dataType,
                if (dimensions == SCALAR) ValueRank.Scalar.value else dimensions,
                if (dimensions == SCALAR) null else Array(dimensions) { UInteger.MIN },
                LocalizedText.english(description),
            )

        const val SCALAR = 0
        const val ONE_DIMENSION = 1
        const val TWO_DIMENSIONS = 2
    }
}
