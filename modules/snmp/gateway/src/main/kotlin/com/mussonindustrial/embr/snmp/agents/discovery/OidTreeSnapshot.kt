package com.mussonindustrial.embr.snmp.agents.discovery

import java.time.Instant
import org.snmp4j.smi.OID

data class OidTreeSnapshot(
    val oid: OID,
    val isFolder: Boolean,
    val areChildrenKnown: Boolean,
    val loadedAt: Instant?,
    val displayName: String,
    val presentedParent: OID?,
)
