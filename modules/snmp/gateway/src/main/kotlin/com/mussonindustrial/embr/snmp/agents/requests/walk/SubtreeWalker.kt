package com.mussonindustrial.embr.snmp.agents.requests.walk

import com.mussonindustrial.embr.snmp.agents.channel.SnmpAgentChannel
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.mp.SnmpConstants
import org.snmp4j.smi.OID
import org.snmp4j.smi.VariableBinding

class SubtreeWalker(channel: SnmpAgentChannel) : OidTraversal<SubtreeWalker.Walk>(channel) {

    fun walk(request: WalkRequest): CompletableFuture<WalkResult> {
        val walk = Walk(request)
        return traverse(request.startAfter, walk).thenApply { end -> WalkResult(walk.leaves, end) }
    }

    override fun createRequest(cursor: OID, state: Walk): PDU {
        val usesGetBulk = channel.readTarget.version != SnmpConstants.version1
        return channel.createReadPdu(if (usesGetBulk) PDU.GETBULK else PDU.GETNEXT).apply {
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
        channel.profile.rejectBulkRepetitions(request.maxRepetitions)
    }

    private fun repetitionsFor(cursor: OID, remainingLeaves: Int): Int {
        val estimatedBindingSize = cursor.size() + ESTIMATED_BINDING_OVERHEAD
        val fitting = channel.profile.maxResponsePduSize / estimatedBindingSize
        return fitting.coerceIn(1, channel.profile.maxBulkRepetitions).coerceAtMost(remainingLeaves)
    }

    class Walk(val request: WalkRequest) {
        val leaves = mutableListOf<VariableBinding>()

        val remainingLeaves: Int
            get() = request.leafLimit - leaves.size
    }

    private companion object {
        const val ESTIMATED_BINDING_OVERHEAD = 24
    }
}
