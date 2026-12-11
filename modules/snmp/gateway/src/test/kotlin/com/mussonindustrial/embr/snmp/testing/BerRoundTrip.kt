package com.mussonindustrial.embr.snmp.testing

import java.nio.ByteBuffer
import org.snmp4j.PDU
import org.snmp4j.asn1.BERInputStream
import org.snmp4j.asn1.BEROutputStream

fun PDU.throughBer(): PDU {
    val encoded = BEROutputStream(ByteBuffer.allocate(berLength))
    encodeBER(encoded)
    return PDU().apply { decodeBER(BERInputStream(ByteBuffer.wrap(encoded.buffer.array()))) }
}
