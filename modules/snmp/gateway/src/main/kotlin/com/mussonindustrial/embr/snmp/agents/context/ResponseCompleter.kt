package com.mussonindustrial.embr.snmp.agents.context

import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.Snmp
import org.snmp4j.event.ResponseEvent
import org.snmp4j.event.ResponseListener
import org.snmp4j.smi.Address

class ResponseCompleter(private val response: CompletableFuture<PDU?>) : ResponseListener {
    override fun <A : Address?> onResponse(event: ResponseEvent<A>) {
        (event.source as? Snmp)?.cancel(event.request, this)
        response.complete(event.response)
    }
}
