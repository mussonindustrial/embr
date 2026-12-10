package com.mussonindustrial.embr.snmp.util

import com.mussonindustrial.embr.snmp.model.NumericOid
import com.mussonindustrial.embr.snmp.model.Oid
import org.snmp4j.smi.OID

fun Oid.toSnmp4j(): OID = OID((this as? NumericOid ?: NumericOid.parse(numeric)).toIntArray())

fun OID.toOid(): NumericOid = NumericOid(value)
