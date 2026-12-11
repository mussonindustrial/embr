package com.mussonindustrial.embr.snmp.util

import com.mussonindustrial.embr.snmp.model.Oid
import org.snmp4j.smi.OID

fun Oid.toSnmp4j(): OID = OID(toIntArray())

fun OID.toOid(): Oid = Oid.of(value)
