package com.mussonindustrial.embr.snmp.mibs

import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.opc.types.SnmpDataType

data class MibObject(
    val oid: Oid,
    val module: String,
    val name: String,
    val kind: Kind,
    val dataType: SnmpDataType? = null,
    val enums: Map<Long, String> = emptyMap(),
    val displayHint: String? = null,
    val units: String? = null,
    val access: String? = null,
    val index: List<String> = emptyList(),
    val description: String? = null,
) {
    val qualifiedName: String
        get() = "$module$SEPARATOR$name"

    val isWritable: Boolean
        get() = access == "read-write" || access == "read-create" || access == "write-only"

    enum class Kind {
        NODE,
        TABLE,
        ROW,
        COLUMN,
        SCALAR,
        NOTIFICATION,
        OTHER,
    }

    companion object {
        const val SEPARATOR = "::"
    }
}
