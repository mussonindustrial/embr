package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.util.toSnmp4j
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.mp.SnmpConstants
import org.snmp4j.smi.VariableBinding

class SubtreeWalker(client: SnmpAgentClient) : OidTraverser<SubtreeWalker.Walk>(client) {

    fun walk(request: Request): CompletableFuture<Result> {
        val walk = Walk(request)
        return traverse(request.startAfter, walk).thenApply { end -> Result(walk.leaves, end) }
    }

    override fun createRequest(cursor: Oid, state: Walk): PDU {
        val usesGetBulk = client.readTarget.version != SnmpConstants.version1
        return client.createReadPdu(if (usesGetBulk) PDU.GETBULK else PDU.GETNEXT).apply {
            add(VariableBinding(cursor.toSnmp4j()))
            if (usesGetBulk) maxRepetitions = repetitionsFor(cursor, state.remainingLeaves)
        }
    }

    override fun priorityOf(state: Walk): RequestPriority = state.request.priority

    override fun isInScope(oid: Oid, state: Walk): Boolean = oid.startsWith(state.request.root)

    override fun recordReachesLimit(result: OidValue<SnmpResult>, state: Walk): Boolean {
        state.leaves += result
        return state.remainingLeaves <= 0
    }

    override fun cursorAfter(oid: Oid, state: Walk): Oid = oid

    override fun mayRetryUnanswered(request: PDU): Boolean =
        request.type == PDU.GETBULK && request.maxRepetitions > 1

    override fun adaptToUnanswered(request: PDU) {
        client.profile.rejectBulkRepetitions(request.maxRepetitions)
    }

    private fun repetitionsFor(cursor: Oid, remainingLeaves: Int): Int {
        val estimatedBindingSize = cursor.size + ESTIMATED_BINDING_OVERHEAD
        val fitting = client.profile.maxResponsePduSize / estimatedBindingSize
        return fitting.coerceIn(1, client.profile.maxBulkRepetitions).coerceAtMost(remainingLeaves)
    }

    class Walk(val request: Request) {
        val leaves = mutableListOf<OidValue<SnmpResult>>()

        val remainingLeaves: Int
            get() = request.leafLimit - leaves.size
    }

    private companion object {
        const val ESTIMATED_BINDING_OVERHEAD = 24
    }

    data class Request(
        val root: Oid,
        val priority: RequestPriority,
        val startAfter: Oid = root,
        val leafLimit: Int = Int.MAX_VALUE,
    )

    data class Result(val leaves: List<OidValue<SnmpResult>>, val end: OidTraverser.End)
}
