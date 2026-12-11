package com.mussonindustrial.embr.snmp.agents.walking

import com.mussonindustrial.embr.snmp.agents.scheduling.RequestOutcome
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentChannel
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.util.completed
import com.mussonindustrial.embr.snmp.util.toOidResult
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU

class OidTraverser(private val channel: SnmpAgentChannel) {

    internal fun traverse(cursor: Oid, walk: OidTraversal): CompletableFuture<End> =
        attempt(walk.requestAt(cursor), cursor, walk, failedLarger = null)

    private fun attempt(
        request: PDU,
        cursor: Oid,
        walk: OidTraversal,
        failedLarger: PDU?,
    ): CompletableFuture<End> {
        val isTentative = failedLarger == null && walk.smallerRequestThan(request) != null
        return channel.send(request, channel.readTarget, walk.priority, isTentative).thenCompose {
            outcome ->
            when (outcome) {
                RequestOutcome.NotSent -> completed(End.NO_RESPONSE)
                is RequestOutcome.Unanswered ->
                    if (failedLarger == null || outcome.agentAnsweredMeanwhile) {
                        retrySmaller(request, cursor, walk, End.NO_RESPONSE)
                    } else {
                        completed(End.NO_RESPONSE)
                    }
                is RequestOutcome.Answered ->
                    if (walk.isUnusable(request, outcome.response)) {
                        retrySmaller(request, cursor, walk, End.AGENT_ERROR)
                    } else {
                        if (failedLarger != null) walk.onSmallerAnswered()
                        continueAfter(outcome.response, cursor, walk)
                    }
            }
        }
    }

    private fun retrySmaller(
        request: PDU,
        cursor: Oid,
        walk: OidTraversal,
        endWithoutSmaller: End,
    ): CompletableFuture<End> {
        val smaller = walk.smallerRequestThan(request) ?: return completed(endWithoutSmaller)
        return attempt(smaller, cursor, walk, failedLarger = request)
    }

    private fun continueAfter(
        response: PDU,
        cursor: Oid,
        walk: OidTraversal,
    ): CompletableFuture<End> {
        if (response.errorStatus == PDU.noSuchName) return completed(End.EXHAUSTED)
        if (response.errorStatus != PDU.noError) return completed(End.AGENT_ERROR)

        var previous = cursor
        for (result in response.variableBindings.map { it.toOidResult() }) {
            when {
                result.value == SnmpResult.NotFound || !walk.isInScope(result.oid) ->
                    return completed(End.EXHAUSTED)
                result.oid <= previous -> return completed(End.OUT_OF_ORDER)
                walk.recordReachesLimit(result) -> return completed(End.LIMIT_REACHED)
            }
            previous = result.oid
        }
        if (previous == cursor) return completed(End.EXHAUSTED)
        val next = walk.cursorAfter(previous) ?: return completed(End.EXHAUSTED)
        return traverse(next, walk)
    }

    enum class End(val isFailure: Boolean) {
        EXHAUSTED(false),
        LIMIT_REACHED(false),
        NO_RESPONSE(true),
        AGENT_ERROR(true),
        OUT_OF_ORDER(true),
    }
}
