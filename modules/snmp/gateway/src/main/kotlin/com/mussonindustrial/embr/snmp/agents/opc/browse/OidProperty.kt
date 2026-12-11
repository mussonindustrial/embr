package com.mussonindustrial.embr.snmp.agents.opc.browse

import com.mussonindustrial.embr.snmp.agents.objects.ObjectModel
import com.mussonindustrial.embr.snmp.mibs.MibObject
import org.eclipse.milo.opcua.sdk.core.ValueRank
import org.eclipse.milo.opcua.stack.core.NodeIds
import org.eclipse.milo.opcua.stack.core.OpcUaDataType
import org.eclipse.milo.opcua.stack.core.encoding.EncodingContext
import org.eclipse.milo.opcua.stack.core.types.builtin.ExtensionObject
import org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId
import org.eclipse.milo.opcua.stack.core.types.structured.EnumValueType

enum class OidProperty(
    val nodeName: String,
    val dataType: NodeId,
    val valueRank: Int,
    val appliesTo: (Source) -> Boolean,
    val valueOf: (Source) -> Any?,
) {
    DATA_TYPE(
        "DataType",
        OpcUaDataType.String.nodeId,
        ValueRank.Scalar.value,
        { true },
        { it.descriptor?.dataType?.displayName ?: it.definition?.dataType?.displayName },
    ),
    ENUM_VALUES(
        "EnumValues",
        NodeIds.EnumValueType,
        ValueRank.OneDimension.value,
        { it.definition?.enums?.isNotEmpty() == true },
        { source ->
            source.definition
                ?.enums
                .orEmpty()
                .map { (value, label) ->
                    ExtensionObject.encode(
                        source.encodingContext,
                        EnumValueType(
                            value,
                            LocalizedText.english(label),
                            LocalizedText.NULL_VALUE,
                        ),
                    )
                }
                .toTypedArray()
        },
    );

    data class Source(
        val descriptor: ObjectModel.Descriptor?,
        val definition: MibObject?,
        val encodingContext: EncodingContext,
    )

    companion object {
        fun from(nodeName: String): OidProperty? = entries.firstOrNull { it.nodeName == nodeName }
    }
}
