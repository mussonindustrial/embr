package com.mussonindustrial.embr.snmp.agents.opc.browse

import com.mussonindustrial.embr.snmp.mibs.MibIndex
import com.mussonindustrial.embr.snmp.mibs.MibObject
import com.mussonindustrial.embr.snmp.model.Oid

data class OidNodePath(
    val oid: Oid,
    val property: String?,
    val naming: OidNaming = OidNaming.NUMERIC,
) {

    val hasProperty: Boolean
        get() = property != null

    fun toIdentifier(mibs: MibIndex): String {
        val name = naming.nameOf(oid, mibs)
        return if (property == null) name else "$name$PROPERTY_SEPARATOR$property"
    }

    companion object {
        private const val PROPERTY_SEPARATOR = "/"

        fun isOidPath(path: String): Boolean {
            val head = path.substringBefore(PROPERTY_SEPARATOR)
            val first = head.firstOrNull() ?: return false
            return first.isDigit() ||
                first == '.' ||
                first.isLowerCase() ||
                MibObject.SEPARATOR in head
        }

        fun parse(path: String, mibs: MibIndex): OidNodePath? {
            if (!isOidPath(path)) return null
            val head = path.substringBefore(PROPERTY_SEPARATOR)
            val property = path.substringAfter(PROPERTY_SEPARATOR, "").takeIf { it.isNotBlank() }
            if (Oid.isOid(head)) return OidNodePath(Oid.parse(head), property)
            val resolved = mibs.resolve(head) as? MibIndex.Resolution.Resolved ?: return null
            return OidNodePath(resolved.oid, property, OidNaming.SYMBOLIC)
        }

        fun unresolvedReason(path: String, mibs: MibIndex): String =
            when (val resolution = mibs.resolve(path.substringBefore(PROPERTY_SEPARATOR))) {
                is MibIndex.Resolution.Unknown -> resolution.reason
                is MibIndex.Resolution.Ambiguous ->
                    "'${resolution.name}' is defined by ${resolution.candidates.joinToString()}; qualify it with its module."
                is MibIndex.Resolution.Resolved -> "It resolves to ${resolution.oid}."
            }
    }
}
