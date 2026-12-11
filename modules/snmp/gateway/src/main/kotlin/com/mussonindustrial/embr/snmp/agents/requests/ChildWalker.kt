package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.util.completed
import com.mussonindustrial.embr.snmp.util.toSnmp4j
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.smi.VariableBinding

class ChildWalker(client: SnmpAgentClient) : OidTraverser<ChildWalker.Walk>(client) {

    fun walk(
        parent: Oid,
        priority: RequestPriority,
        limit: Int,
        afterChildArc: Int? = null,
    ): CompletableFuture<Result> {
        if (limit <= 0) return completed(Result(emptyList(), OidTraverser.End.LIMIT_REACHED))
        val cursor =
            if (afterChildArc == null) firstCursorUnder(parent)
            else
                pastSubtreeOf(parent, afterChildArc)
                    ?: return completed(Result(emptyList(), OidTraverser.End.EXHAUSTED))
        val walk = Walk(parent, priority, limit)
        return traverse(cursor, walk).thenApply { end -> Result(walk.children, end) }
    }

    override fun createRequest(cursor: Oid, state: Walk): PDU =
        client.createReadPdu(PDU.GETNEXT).apply { add(VariableBinding(cursor.toSnmp4j())) }

    override fun priorityOf(state: Walk): RequestPriority = state.priority

    override fun isInScope(oid: Oid, state: Walk): Boolean =
        oid.startsWith(state.parent) && oid.size > state.parent.size

    override fun recordReachesLimit(result: OidValue<SnmpResult>, state: Walk): Boolean {
        state.children += result
        return state.children.size >= state.limit
    }

    override fun cursorAfter(oid: Oid, state: Walk): Oid? =
        pastSubtreeOf(state.parent, oid[state.parent.size])

    private fun pastSubtreeOf(parent: Oid, childArc: Int): Oid? =
        when {
            parent.isRoot -> firstOidAfterTopLevelArc(childArc)
            Integer.compareUnsigned(childArc, LAST_SIGNED_ARC) >= 0 -> null
            else -> parent.child(childArc).child(LAST_SIGNED_ARC)
        }

    private fun firstOidAfterTopLevelArc(arc: Int): Oid? =
        if (arc >= LAST_TOP_LEVEL_ARC) null else Oid.of(intArrayOf(arc + 1, 0))

    private fun firstCursorUnder(parent: Oid): Oid {
        var cursor = parent
        while (cursor.size < MINIMUM_ENCODABLE_ARCS) cursor = cursor.child(0)
        return cursor
    }

    class Walk(val parent: Oid, val priority: RequestPriority, val limit: Int) {
        val children = mutableListOf<OidValue<SnmpResult>>()
    }

    data class Result(val children: List<OidValue<SnmpResult>>, val end: OidTraverser.End)

    private companion object {
        const val LAST_SIGNED_ARC = Int.MAX_VALUE
        const val LAST_TOP_LEVEL_ARC = 2
        const val MINIMUM_ENCODABLE_ARCS = 2
    }
}
