package com.mussonindustrial.embr.snmp.agents.reading

import com.mussonindustrial.embr.snmp.agents.scheduling.RequestOutcome
import com.mussonindustrial.embr.snmp.agents.values.SnmpError
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU

internal interface SnmpBatchPolicy<T, R, O> {

    val isolatesFailures: Boolean
        get() = false

    fun sendBatch(
        items: List<T>,
        options: O,
        isTentative: Boolean,
    ): CompletableFuture<RequestOutcome>

    fun resultsOf(items: List<T>, response: PDU): List<Pair<T, R>>

    fun failuresOf(items: List<T>, error: SnmpError?): List<Pair<T, R>>

    fun isFailure(result: R): Boolean

    fun mayRetryWithout(error: SnmpError): Boolean = true

    fun onTooBig(items: List<T>) {}

    fun onOnlySinglesAnswered(items: List<T>) {}

    fun onCulprit(item: T, result: R) {}
}
