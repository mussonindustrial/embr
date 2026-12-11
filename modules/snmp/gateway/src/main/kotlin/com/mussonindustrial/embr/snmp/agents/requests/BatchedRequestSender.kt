package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.util.allOf
import com.mussonindustrial.embr.snmp.util.completed
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU

abstract class BatchedRequestSender<T, R, O>(protected val client: SnmpAgentClient) {

    protected val packer = PduPacker(client.profile)

    protected abstract fun send(items: List<T>, options: O): CompletableFuture<PDU?>

    protected abstract fun answered(items: List<T>, response: PDU): List<Pair<T, R>>

    protected abstract fun failed(items: List<T>, error: SnmpError?): List<Pair<T, R>>

    protected open fun mayRetryWithout(error: SnmpError): Boolean = true

    protected open fun mayRetryUnanswered(items: List<T>): Boolean = false

    protected open fun onTooBig(items: List<T>) {}

    protected open fun onRejected(item: T, response: PDU) {}

    protected fun execute(items: List<T>, options: O): CompletableFuture<List<Pair<T, R>>> {
        if (items.isEmpty()) return completed(emptyList())
        return send(items, options).thenCompose { response ->
            when {
                response == null && mayRetryUnanswered(items) -> executeInHalves(items, options)
                response == null -> completed(failed(items, null))
                response.errorStatus == PDU.noError -> completed(answered(items, response))
                response.errorStatus == PDU.tooBig -> executeAfterTooBig(items, options)
                response.rejectsOneOf(items) -> executeWithoutRejected(items, response, options)
                else -> completed(failed(items, SnmpError.of(response.errorStatus)))
            }
        }
    }

    private fun executeAfterTooBig(
        items: List<T>,
        options: O,
    ): CompletableFuture<List<Pair<T, R>>> {
        onTooBig(items)
        if (items.size == 1) return completed(failed(items, SnmpError.TOO_BIG))
        return executeInHalves(items, options)
    }

    private fun executeInHalves(
        items: List<T>,
        options: O,
    ): CompletableFuture<List<Pair<T, R>>> {
        val firstHalfSize = (items.size + 1) / 2
        return listOf(
                execute(items.take(firstHalfSize), options),
                execute(items.drop(firstHalfSize), options),
            )
            .allOf()
            .thenApply { it.flatten() }
    }

    private fun executeWithoutRejected(
        items: List<T>,
        response: PDU,
        options: O,
    ): CompletableFuture<List<Pair<T, R>>> {
        val rejected = items[response.errorIndex - 1]
        onRejected(rejected, response)
        return execute(items - rejected, options).thenApply {
            failed(listOf(rejected), SnmpError.of(response.errorStatus)) + it
        }
    }

    private fun PDU.rejectsOneOf(items: List<T>): Boolean =
        errorIndex in 1..items.size && mayRetryWithout(SnmpError.of(errorStatus))
}
