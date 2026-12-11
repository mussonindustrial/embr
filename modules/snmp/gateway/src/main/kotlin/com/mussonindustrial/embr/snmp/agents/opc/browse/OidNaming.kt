package com.mussonindustrial.embr.snmp.agents.opc.browse

import com.mussonindustrial.embr.snmp.mibs.MibIndex
import com.mussonindustrial.embr.snmp.model.Oid

enum class OidNaming(val folderName: String) {
    NUMERIC("Numeric"),
    SYMBOLIC("Symbolic");

    fun nameOf(oid: Oid, mibs: MibIndex): String =
        when (this) {
            NUMERIC -> oid.numeric
            SYMBOLIC -> mibs.symbolicName(oid) ?: oid.numeric
        }
}
