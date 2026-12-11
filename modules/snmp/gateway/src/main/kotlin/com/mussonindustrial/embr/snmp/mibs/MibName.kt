package com.mussonindustrial.embr.snmp.mibs

import com.mussonindustrial.embr.snmp.model.Oid

data class MibName(val name: String, val module: String, val oid: Oid, val isStandard: Boolean) {
    val qualifiedName: String
        get() = "$module${MibObject.SEPARATOR}$name"
}
