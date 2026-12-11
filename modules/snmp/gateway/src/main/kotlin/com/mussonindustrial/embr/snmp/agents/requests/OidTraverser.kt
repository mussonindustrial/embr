package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestOutcome
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.util.completed
import com.mussonindustrial.embr.snmp.util.toOidResult
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU

abstract class OidTraverser<S>(protected val client: SnmpAgentClient) {

    protected abstract fun createRequest(cursor: Oid, state: S): PDU

    protected abstract fun priorityOf(state: S): RequestPriority

    protected abstract fun isInScope(oid: Oid, state: S): Boolean

    protected abstract fun recordReachesLimit(result: OidValue<SnmpResult>, state: S): Boolean

    protected abstract fun cursorAfter(oid: Oid, state: S): Oid?

    protected open fun smallerRequestThan(request: PDU): PDU? = null

    protected open fun isUnusable(request: PDU, response: PDU): Boolean = false

    protected open fun onSmallerAnswered() {}

    protected fun traverse(cursor: Oid, state: S): CompletableFuture<End> =
        attempt(createRequest(cursor, state), cursor, state, failedLarger = null)

    private fun attempt(
        request: PDU,
        cursor: Oid,
        state: S,
        failedLarger: PDU?,
    ): CompletableFuture<End> {
        val isTentative = failedLarger == null && smallerRequestThan(request) != null
        return client
            .send(request, client.readTarget, priorityOf(state), isTentative)
            .thenCompose { outcome ->
                when (outcome) {
                    RequestOutcome.NotSent -> completed(End.NO_RESPONSE)
                    is RequestOutcome.Unanswered ->
                        if (failedLarger == null || outcome.agentAnsweredMeanwhile) {
                            retrySmaller(request, cursor, state, End.NO_RESPONSE)
                        } else {
                            completed(End.NO_RESPONSE)
                        }
                    is RequestOutcome.Answered ->
                        if (isUnusable(request, outcome.response)) {
                            retrySmaller(request, cursor, state, End.AGENT_ERROR)
                        } else {
                            if (failedLarger != null) onSmallerAnswered()
                            continueAfter(outcome.response, cursor, state)
                        }
                }
            }
    }

    private fun retrySmaller(
        request: PDU,
        cursor: Oid,
        state: S,
        endWithoutSmaller: End,
    ): CompletableFuture<End> {
        val smaller = smallerRequestThan(request) ?: return completed(endWithoutSmaller)
        return attempt(smaller, cursor, state, failedLarger = request)
    }

    private fun continueAfter(
        response: PDU,
        cursor: Oid,
        state: S,
    ): CompletableFuture<End> {
        if (response.errorStatus == PDU.noSuchName) return completed(End.EXHAUSTED)
        if (response.errorStatus != PDU.noError) return completed(End.AGENT_ERROR)

        var previous = cursor
        for (result in response.variableBindings.map { it.toOidResult() }) {
            when {
                result.value == SnmpResult.NotFound || !isInScope(result.oid, state) ->
                    return completed(End.EXHAUSTED)
                result.oid <= previous -> return completed(End.OUT_OF_ORDER)
                recordReachesLimit(result, state) -> return completed(End.LIMIT_REACHED)
            }
            previous = result.oid
        }
        if (previous == cursor) return completed(End.EXHAUSTED)
        val next = cursorAfter(previous, state) ?: return completed(End.EXHAUSTED)
        return traverse(next, state)
    }

    enum class End(val isFailure: Boolean) {
        EXHAUSTED(false),
        LIMIT_REACHED(false),
        NO_RESPONSE(true),
        AGENT_ERROR(true),
        OUT_OF_ORDER(true),
    }
}
