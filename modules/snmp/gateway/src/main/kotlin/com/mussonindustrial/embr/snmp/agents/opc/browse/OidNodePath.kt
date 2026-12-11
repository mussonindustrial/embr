package com.mussonindustrial.embr.snmp.agents.opc.browse

import com.mussonindustrial.embr.snmp.model.Oid

data class OidNodePath(val oid: Oid, val property: String?) {

    val hasProperty: Boolean
        get() = property != null

    fun toIdentifier(): String = if (property == null) oid.numeric else "${oid.numeric}/$property"

    companion object {
        fun parse(path: String): OidNodePath? {
            val parts = path.split("/", limit = 2)
            if (!Oid.isOid(parts[0])) return null
            return OidNodePath(Oid.parse(parts[0]), parts.getOrNull(1)?.takeIf { it.isNotBlank() })
        }
    }
}
