package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.mp.SnmpConstants
import org.snmp4j.smi.OID
import org.snmp4j.smi.VariableBinding

class SubtreeWalker(client: SnmpAgentClient) : OidTraverser<SubtreeWalker.Walk>(client) {

    fun walk(request: Request): CompletableFuture<Result> {
        val walk = Walk(request)
        return traverse(request.startAfter, walk).thenApply { end -> Result(walk.leaves, end) }
    }

    override fun createRequest(cursor: OID, state: Walk): PDU {
        val usesGetBulk = client.readTarget.version != SnmpConstants.version1
        return client.createReadPdu(if (usesGetBulk) PDU.GETBULK else PDU.GETNEXT).apply {
            add(VariableBinding(cursor))
            if (usesGetBulk) maxRepetitions = repetitionsFor(cursor, state.remainingLeaves)
        }
    }

    override fun priorityOf(state: Walk): RequestPriority = state.request.priority

    override fun isInScope(oid: OID, state: Walk): Boolean = oid.startsWith(state.request.root)

    override fun recordReachesLimit(binding: VariableBinding, state: Walk): Boolean {
        state.leaves += binding
        return state.remainingLeaves <= 0
    }

    override fun cursorAfter(oid: OID, state: Walk): OID = oid

    override fun mayRetryUnanswered(request: PDU): Boolean =
        request.type == PDU.GETBULK && request.maxRepetitions > 1

    override fun adaptToUnanswered(request: PDU) {
        client.profile.rejectBulkRepetitions(request.maxRepetitions)
    }

    private fun repetitionsFor(cursor: OID, remainingLeaves: Int): Int {
        val estimatedBindingSize = cursor.size() + ESTIMATED_BINDING_OVERHEAD
        val fitting = client.profile.maxResponsePduSize / estimatedBindingSize
        return fitting.coerceIn(1, client.profile.maxBulkRepetitions).coerceAtMost(remainingLeaves)
    }

    class Walk(val request: Request) {
        val leaves = mutableListOf<VariableBinding>()

        val remainingLeaves: Int
            get() = request.leafLimit - leaves.size
    }

    private companion object {
        const val ESTIMATED_BINDING_OVERHEAD = 24
    }

    data class Request(
        val root: OID,
        val priority: RequestPriority,
        val startAfter: OID = root,
        val leafLimit: Int = Int.MAX_VALUE,
    )

    data class Result(val leaves: List<VariableBinding>, val end: OidTraverser.End)
}
