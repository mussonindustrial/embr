package com.mussonindustrial.embr.snmp.agents.requests

import java.util.concurrent.CompletableFuture

fun <T> List<CompletableFuture<T>>.allOf(): CompletableFuture<List<T>> =
    CompletableFuture.allOf(*toTypedArray()).thenApply { map { it.join() } }

fun <T> completed(value: T): CompletableFuture<T> = CompletableFuture.completedFuture(value)
