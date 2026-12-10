package com.mussonindustrial.embr.snmp.model

import org.snmp4j.smi.OID

fun OID.arcsAfter(prefix: OID): OID = OID(value.copyOfRange(prefix.size(), size()))

fun OID.extendedBy(arcs: OID): OID = OID(this).append(arcs)

fun OID.extendedBy(arc: Int): OID = OID(this).append(arc)
