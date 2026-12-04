package com.mussonindustrial.ignition.embr.periscope.js

import com.mussonindustrial.embr.perspective.common.exceptions.JavaScriptException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

class PendingReplies {

    class PendingReply(val id: String) {
        val value = CompletableFuture<String>()
    }

    private val nextId = AtomicLong()
    private val pendingById = ConcurrentHashMap<String, PendingReply>()

    fun open(): PendingReply {
        val pending = PendingReply(nextId.incrementAndGet().toString())
        pendingById[pending.id] = pending
        return pending
    }

    fun complete(reply: BridgeReply) {
        val pending = pendingById.remove(reply.id) ?: return

        if (reply.isSuccess) {
            pending.value.complete(reply.value)
        } else {
            pending.value.completeExceptionally(JavaScriptException(reply.value))
        }
    }

    fun close(pending: PendingReply) {
        pendingById.remove(pending.id)
    }
}
