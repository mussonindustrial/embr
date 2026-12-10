package com.mussonindustrial.embr.snmp.agents.requests.walk

import com.mussonindustrial.embr.snmp.agents.channel.SnmpAgentChannel
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.util.completed
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.smi.OID
import org.snmp4j.smi.VariableBinding

abstract class OidTraversal<S>(protected val channel: SnmpAgentChannel) {

    protected abstract fun createRequest(cursor: OID, state: S): PDU

    protected abstract fun priorityOf(state: S): RequestPriority

    protected abstract fun isInScope(oid: OID, state: S): Boolean

    protected abstract fun recordReachesLimit(binding: VariableBinding, state: S): Boolean

    protected abstract fun cursorAfter(oid: OID, state: S): OID?

    protected open fun mayRetryUnanswered(request: PDU): Boolean = false

    protected open fun adaptToUnanswered(request: PDU) {}

    protected fun traverse(cursor: OID, state: S): CompletableFuture<TraversalEnd> {
        val request = createRequest(cursor, state)
        val mayRetry = mayRetryUnanswered(request)
        return channel
            .send(request, channel.readTarget, priorityOf(state), mayGoUnanswered = mayRetry)
            .thenCompose { response ->
                if (response == null && mayRetry) {
                    adaptToUnanswered(request)
                    traverse(cursor, state)
                } else {
                    continueAfter(response, cursor, state)
                }
            }
    }

    private fun continueAfter(
        response: PDU?,
        cursor: OID,
        state: S,
    ): CompletableFuture<TraversalEnd> {
        if (response == null) return completed(TraversalEnd.NO_RESPONSE)
        if (response.errorStatus == PDU.noSuchName) return completed(TraversalEnd.EXHAUSTED)
        if (response.errorStatus != PDU.noError) return completed(TraversalEnd.AGENT_ERROR)

        var previous = cursor
        for (binding in response.variableBindings) {
            when {
                binding.isException || !isInScope(binding.oid, state) ->
                    return completed(TraversalEnd.EXHAUSTED)
                binding.oid <= previous -> return completed(TraversalEnd.OUT_OF_ORDER)
                recordReachesLimit(binding, state) -> return completed(TraversalEnd.LIMIT_REACHED)
            }
            previous = binding.oid
        }
        if (previous == cursor) return completed(TraversalEnd.EXHAUSTED)
        val next = cursorAfter(previous, state) ?: return completed(TraversalEnd.EXHAUSTED)
        return traverse(next, state)
    }
}
