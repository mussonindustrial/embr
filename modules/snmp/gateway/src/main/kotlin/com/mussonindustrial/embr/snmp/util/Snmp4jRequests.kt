package com.mussonindustrial.embr.snmp.util

import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.Snmp
import org.snmp4j.Target
import org.snmp4j.event.ResponseEvent
import org.snmp4j.event.ResponseListener
import org.snmp4j.smi.Address

fun Snmp.sendAsync(request: PDU, target: Target<Address>): CompletableFuture<PDU?> {
    val response = CompletableFuture<PDU?>()
    val listener =
        object : ResponseListener {
            override fun <A : Address?> onResponse(event: ResponseEvent<A>) {
                cancel(event.request, this)
                response.complete(event.response)
            }
        }
    send(request, target, null, listener)
    return response
}
