package com.mussonindustrial.embr.snmp.agents.discovery

import org.snmp4j.smi.OID

data class PresentedChild(val oid: OID, val displayName: String, val isFolder: Boolean)
