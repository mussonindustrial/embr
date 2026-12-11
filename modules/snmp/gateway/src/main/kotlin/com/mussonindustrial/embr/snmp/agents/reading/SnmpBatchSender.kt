package com.mussonindustrial.embr.snmp.agents.reading

import com.mussonindustrial.embr.snmp.agents.scheduling.RequestOutcome
import com.mussonindustrial.embr.snmp.agents.values.SnmpError
import com.mussonindustrial.embr.snmp.util.allOf
import com.mussonindustrial.embr.snmp.util.completed
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU

internal class SnmpBatchSender<T, R, O>(private val policy: SnmpBatchPolicy<T, R, O>) {

    fun execute(
        items: List<T>,
        options: O,
        isTentative: Boolean = mayIsolate(items),
    ): CompletableFuture<List<Pair<T, R>>> =
        attempt(items, options, Mode.FIRST, isTentative).thenApply { it.results }

    private fun attempt(
        items: List<T>,
        options: O,
        mode: Mode,
        isTentative: Boolean,
    ): CompletableFuture<Attempt<T, R>> {
        if (items.isEmpty()) return completed(Attempt(emptyList(), true, true))
        return policy.sendBatch(items, options, isTentative).thenCompose { outcome ->
            when (outcome) {
                RequestOutcome.NotSent -> completed(unanswered(items, agentWasAlive = false))
                is RequestOutcome.Unanswered -> afterUnanswered(items, options, outcome, mode)
                is RequestOutcome.Answered ->
                    afterAnswered(items, options, outcome.response, mode).thenApply {
                        Attempt(it, wasAnswered = true, agentWasAlive = true)
                    }
            }
        }
    }

    private fun afterAnswered(
        items: List<T>,
        options: O,
        response: PDU,
        mode: Mode,
    ): CompletableFuture<List<Pair<T, R>>> =
        when {
            response.errorStatus == PDU.noError -> completed(policy.resultsOf(items, response))
            response.errorStatus == PDU.tooBig -> executeAfterTooBig(items, options)
            response.rejectsOneOf(items) -> executeWithoutRejected(items, response, options)
            mode == Mode.FIRST && mayIsolate(items) ->
                isolate(items, options).thenApply { singles ->
                    singles.flatMap { it.results }.also { blameCulprits(it) }
                }
            else -> completed(policy.failuresOf(items, SnmpError.of(response.errorStatus)))
        }

    private fun afterUnanswered(
        items: List<T>,
        options: O,
        outcome: RequestOutcome.Unanswered,
        mode: Mode,
    ): CompletableFuture<Attempt<T, R>> {
        if (mode != Mode.FIRST || !mayIsolate(items)) {
            return completed(unanswered(items, outcome.agentAnsweredMeanwhile))
        }
        val ends = listOf(items.first(), items.last())
        val rest = items.subList(1, items.size - 1)
        return ends
            .map { attempt(listOf(it), options, Mode.SINGLE, isTentative = false) }
            .allOf()
            .thenCompose { endAttempts ->
                val isAlive = outcome.agentAnsweredMeanwhile || endAttempts.any { it.agentWasAlive }
                if (isAlive) {
                    isolate(rest, options).thenApply { afterIsolating(endAttempts + it) }
                } else {
                    completed(unanswered(items, agentWasAlive = false))
                }
            }
    }

    private fun afterIsolating(singles: List<Attempt<T, R>>): Attempt<T, R> {
        val results = singles.flatMap { it.results }
        val isAlive = singles.any { it.wasAnswered }
        if (isAlive && blameCulprits(results).isEmpty())
            policy.onOnlySinglesAnswered(results.map { it.first })
        return Attempt(results, wasAnswered = false, agentWasAlive = isAlive)
    }

    private fun isolate(items: List<T>, options: O): CompletableFuture<List<Attempt<T, R>>> =
        items.map { attempt(listOf(it), options, Mode.SINGLE, isTentative = true) }.allOf()

    private fun blameCulprits(results: List<Pair<T, R>>): List<Pair<T, R>> {
        val failures = results.filter { policy.isFailure(it.second) }
        if (results.size > 1 && failures.size == results.size) return emptyList()
        return failures.onEach { (item, result) -> policy.onCulprit(item, result) }
    }

    private fun executeAfterTooBig(
        items: List<T>,
        options: O,
    ): CompletableFuture<List<Pair<T, R>>> {
        policy.onTooBig(items)
        if (items.size == 1) {
            return completed(policy.failuresOf(items, SnmpError.TOO_BIG).also { blameCulprits(it) })
        }
        return items.halves().map { execute(it, options) }.allOf().thenApply { it.flatten() }
    }

    private fun executeWithoutRejected(
        items: List<T>,
        response: PDU,
        options: O,
    ): CompletableFuture<List<Pair<T, R>>> {
        val rejectedItem = items[response.errorIndex - 1]
        val rejected = policy.failuresOf(listOf(rejectedItem), SnmpError.of(response.errorStatus))
        blameCulprits(rejected)
        return execute(items - rejectedItem, options).thenApply { rejected + it }
    }

    private fun mayIsolate(items: List<T>): Boolean = policy.isolatesFailures && items.size > 1

    private fun unanswered(items: List<T>, agentWasAlive: Boolean): Attempt<T, R> =
        Attempt(policy.failuresOf(items, null), wasAnswered = false, agentWasAlive = agentWasAlive)

    private fun List<T>.halves(): List<List<T>> {
        val firstHalfSize = (size + 1) / 2
        return listOf(take(firstHalfSize), drop(firstHalfSize))
    }

    private fun PDU.rejectsOneOf(items: List<T>): Boolean =
        errorIndex in 1..items.size && policy.mayRetryWithout(SnmpError.of(errorStatus))

    private enum class Mode {
        FIRST,
        SINGLE,
    }

    private class Attempt<T, R>(
        val results: List<Pair<T, R>>,
        val wasAnswered: Boolean,
        val agentWasAlive: Boolean,
    )
}
