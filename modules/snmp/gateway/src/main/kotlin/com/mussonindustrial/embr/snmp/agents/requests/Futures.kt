package com.mussonindustrial.embr.snmp.agents.requests

import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

fun <T> List<CompletableFuture<T>>.allOf(): CompletableFuture<List<T>> =
    CompletableFuture.allOf(*toTypedArray()).thenApply { map { it.join() } }

fun <T> completed(value: T): CompletableFuture<T> = CompletableFuture.completedFuture(value)

fun CompletableFuture<*>.awaitAtMost(timeout: Duration) {
    try {
        get(timeout.toMillis(), TimeUnit.MILLISECONDS)
    } catch (_: TimeoutException) {} catch (_: ExecutionException) {}
}
