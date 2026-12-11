package com.mussonindustrial.embr.snmp.agents.transport

import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.Target
import org.snmp4j.smi.Address

interface SnmpAgentSession {
    val readTarget: Target<Address>
    val writeTarget: Target<Address>?

    fun createPdu(target: Target<Address>, type: Int): PDU

    fun send(request: PDU, target: Target<Address>): CompletableFuture<PDU?>
}
