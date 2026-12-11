package com.mussonindustrial.embr.snmp.util

import java.util.concurrent.CompletableFuture

fun <A : Any> searchLargestAccepted(
    accepted: A,
    acceptedSize: Int,
    candidateSize: Int,
    maximumSize: Int,
    probe: (Int) -> CompletableFuture<A?>,
): CompletableFuture<A> {
    val size = minOf(candidateSize, maximumSize)
    if (size <= acceptedSize) return completed(accepted)
    return probe(size).thenCompose { outcome ->
        when {
            outcome == null -> narrow(accepted, acceptedSize + 1, size - 1, probe)
            size >= maximumSize -> completed(outcome)
            else -> searchLargestAccepted(outcome, size, size * 2, maximumSize, probe)
        }
    }
}

private fun <A : Any> narrow(
    accepted: A,
    lowSize: Int,
    highSize: Int,
    probe: (Int) -> CompletableFuture<A?>,
): CompletableFuture<A> {
    if (lowSize > highSize) return completed(accepted)
    val size = (lowSize + highSize + 1) / 2
    return probe(size).thenCompose { outcome ->
        if (outcome == null) narrow(accepted, lowSize, size - 1, probe)
        else narrow(outcome, size + 1, highSize, probe)
    }
}
