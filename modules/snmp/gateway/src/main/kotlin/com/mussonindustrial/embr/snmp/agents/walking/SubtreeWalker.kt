package com.mussonindustrial.embr.snmp.agents.walking

import com.mussonindustrial.embr.snmp.agents.capabilities.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ValuesRead
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEventBus
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentChannel
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.util.toOid
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.mp.SnmpConstants

class SubtreeWalker(
    private val channel: SnmpAgentChannel,
    private val events: SnmpAgentEventBus,
    private val profile: SnmpAgentProfile,
) {
    private val traverser = OidTraverser(channel)

    fun walk(request: Request): CompletableFuture<Result> {
        val walk = Walk(request)
        return traverser.traverse(request.startAfter, walk).thenApply { end ->
            events.publish(ValuesRead(walk.leaves))
            Result(walk.leaves, end)
        }
    }

    private fun usesGetBulk(): Boolean =
        channel.readTarget.version != SnmpConstants.version1 && profile.supportsGetBulk

    private fun bulkRequest(cursor: Oid, repetitions: Int): PDU =
        channel.createReadPdu(PDU.GETBULK, listOf(cursor), repetitions)

    private fun nextRequest(cursor: Oid): PDU = channel.createReadPdu(PDU.GETNEXT, listOf(cursor))

    private fun repetitionsFor(cursor: Oid, remainingLeaves: Int): Int {
        val estimatedBindingSize = cursor.size + ESTIMATED_BINDING_OVERHEAD
        val fitting = profile.maxResponsePduSize / estimatedBindingSize
        return fitting.coerceIn(1, profile.maxBulkRepetitions).coerceAtMost(remainingLeaves)
    }

    private inner class Walk(val request: Request) : OidTraversal {
        val leaves = mutableListOf<OidValue<SnmpResult>>()

        private val remainingLeaves: Int
            get() = request.leafLimit - leaves.size

        override val priority: RequestPriority
            get() = request.priority

        override fun requestAt(cursor: Oid): PDU =
            if (usesGetBulk()) bulkRequest(cursor, repetitionsFor(cursor, remainingLeaves))
            else nextRequest(cursor)

        override fun isInScope(oid: Oid): Boolean =
            oid.startsWith(request.root) && request.endAt?.let { oid <= it } != false

        override fun recordReachesLimit(result: OidValue<SnmpResult>): Boolean {
            leaves += result
            return remainingLeaves <= 0
        }

        override fun cursorAfter(oid: Oid): Oid = oid

        override fun smallerRequestThan(request: PDU): PDU? =
            if (request.type == PDU.GETBULK) nextRequest(request.get(0).oid.toOid()) else null

        override fun isUnusable(request: PDU, response: PDU): Boolean =
            request.type == PDU.GETBULK &&
                (response.errorStatus != PDU.noError || response.size() == 0)

        override fun onSmallerAnswered() =
            events.publish(SnmpAgentEvent.GetBulkFailedWhereGetNextAnswered)
    }

    data class Request(
        val root: Oid,
        val priority: RequestPriority,
        val startAfter: Oid = root,
        val leafLimit: Int = Int.MAX_VALUE,
        val endAt: Oid? = null,
    )

    data class Result(val leaves: List<OidValue<SnmpResult>>, val end: OidTraverser.End)

    private companion object {
        const val ESTIMATED_BINDING_OVERHEAD = 24
    }
}
