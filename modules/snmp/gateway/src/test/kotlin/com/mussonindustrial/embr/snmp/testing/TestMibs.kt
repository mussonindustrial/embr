package com.mussonindustrial.embr.snmp.testing

import org.snmp4j.smi.Gauge32
import org.snmp4j.smi.Integer32
import org.snmp4j.smi.OID
import org.snmp4j.smi.OctetString
import org.snmp4j.smi.TimeTicks

const val SYSTEM = "1.3.6.1.2.1.1"
const val IF_ENTRY = "1.3.6.1.2.1.2.2.1"
const val IF_DESCR = "$IF_ENTRY.2"
const val IF_SPEED = "$IF_ENTRY.5"
const val IF_OPER_STATUS = "$IF_ENTRY.8"

fun FakeAgent.withSystemGroup() = apply {
    mib[OID("$SYSTEM.1.0")] = OctetString("Embr test agent")
    mib[OID("$SYSTEM.2.0")] = OID("1.3.6.1.4.1.248.11.2")
    mib[OID("$SYSTEM.3.0")] = TimeTicks(1000)
    mib[OID("$SYSTEM.5.0")] = OctetString("switch")
}

fun FakeAgent.withInterfaceTable(rows: Int) = apply {
    (1..rows).forEach { index ->
        mib[OID("$IF_DESCR.$index")] = OctetString("port $index")
        mib[OID("$IF_SPEED.$index")] = Gauge32(1_000_000_000)
        mib[OID("$IF_OPER_STATUS.$index")] = Integer32(1)
    }
}
