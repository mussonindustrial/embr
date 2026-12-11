package com.mussonindustrial.embr.snmp.agents.opc.methods

import com.mussonindustrial.embr.snmp.agents.devices.SnmpAgentDevice
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.opc.types.OidValueType
import com.mussonindustrial.embr.snmp.opc.types.toDataValue
import org.eclipse.milo.opcua.sdk.server.methods.MethodInvocationHandler
import org.eclipse.milo.opcua.sdk.server.nodes.UaMethodNode
import org.eclipse.milo.opcua.sdk.server.nodes.UaNodeContext
import org.eclipse.milo.opcua.stack.core.types.builtin.DiagnosticInfo
import org.eclipse.milo.opcua.stack.core.types.builtin.ExtensionObject
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.builtin.QualifiedName
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned.uint
import org.eclipse.milo.opcua.stack.core.types.structured.CallMethodResult

class SnmpAgentMethodNode(
    context: UaNodeContext,
    nodeId: NodeId,
    private val method: SnmpAgentMethod,
    private val device: SnmpAgentDevice,
) :
    UaMethodNode(
        context,
        nodeId,
        QualifiedName.parse(method.browseName),
        LocalizedText.english(method.browseName),
        LocalizedText.english(method.description),
        uint(0),
        uint(0),
        true,
        true,
    ) {

    private val encodingContext = context.server.staticEncodingContext

    init {
        inputArguments = method.inputs()
        outputArguments = method.outputs()
        invocationHandler = MethodInvocationHandler { _, request ->
            respondTo(request.inputArguments.orEmpty().toList())
        }
    }

    private fun respondTo(inputs: List<Variant>): CallMethodResult {
        val output =
            method.invoke(device, inputs, ::encode) ?: return result(StatusCode.BAD, emptyArray())
        return result(StatusCode.GOOD, arrayOf(output))
    }

    private fun encode(value: OidValue<SnmpResult>): ExtensionObject =
        ExtensionObject.encode(
            encodingContext,
            OidValueType(value.oid.numeric, value.value.toDataValue().value.value),
        )

    private fun result(status: StatusCode, outputs: Array<Variant>) =
        CallMethodResult(
            status,
            arrayOfNulls<StatusCode>(0),
            arrayOfNulls<DiagnosticInfo>(0),
            outputs,
        )
}
