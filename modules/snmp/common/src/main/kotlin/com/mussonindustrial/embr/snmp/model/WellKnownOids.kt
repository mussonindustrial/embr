package com.mussonindustrial.embr.snmp.model

object WellKnownOids {
    const val SYS_OBJECT_ID_NUMERIC = "1.3.6.1.2.1.1.2.0"

    val SYSTEM: Oid = Oid.parse("1.3.6.1.2.1.1")
    val SYS_OBJECT_ID: Oid = Oid.parse(SYS_OBJECT_ID_NUMERIC)
    val ENTERPRISES: Oid = Oid.parse("1.3.6.1.4.1")
}
