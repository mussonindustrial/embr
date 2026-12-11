package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.util.toOid
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.mp.SnmpConstants

class SubtreeWalker(client: SnmpAgentClient) : OidTraverser<SubtreeWalker.Walk>(client) {

    fun walk(request: Request): CompletableFuture<Result> {
        val walk = Walk(request)
        return traverse(request.startAfter, walk).thenApply { end -> Result(walk.leaves, end) }
    }

    override fun createRequest(cursor: Oid, state: Walk): PDU =
        if (usesGetBulk()) {
            bulkRequest(cursor, repetitionsFor(cursor, state.remainingLeaves))
        } else {
            nextRequest(cursor)
        }

    override fun priorityOf(state: Walk): RequestPriority = state.request.priority

    override fun isInScope(oid: Oid, state: Walk): Boolean =
        oid.startsWith(state.request.root) && state.request.endAt?.let { oid <= it } != false

    override fun recordReachesLimit(result: OidValue<SnmpResult>, state: Walk): Boolean {
        state.leaves += result
        return state.remainingLeaves <= 0
    }

    override fun cursorAfter(oid: Oid, state: Walk): Oid = oid

    override fun smallerRequestThan(request: PDU): PDU? =
        if (request.type == PDU.GETBULK) nextRequest(request.get(0).oid.toOid()) else null

    override fun isUnusable(request: PDU, response: PDU): Boolean =
        request.type == PDU.GETBULK && (response.errorStatus != PDU.noError || response.size() == 0)

    override fun onSmallerAnswered() =
        client.adaptation.observe(SnmpAgentObservation.GetBulkFailedWhereGetNextAnswered)

    private fun usesGetBulk(): Boolean =
        client.readTarget.version != SnmpConstants.version1 && client.profile.supportsGetBulk

    private fun bulkRequest(cursor: Oid, repetitions: Int): PDU =
        client.createReadPdu(PDU.GETBULK, listOf(cursor), repetitions)

    private fun nextRequest(cursor: Oid): PDU = client.createReadPdu(PDU.GETNEXT, listOf(cursor))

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
        val endAt: Oid? = null,
    )

    data class Result(val leaves: List<OidValue<SnmpResult>>, val end: OidTraverser.End)
}
