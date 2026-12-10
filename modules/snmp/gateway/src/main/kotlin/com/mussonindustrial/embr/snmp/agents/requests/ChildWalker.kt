package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.util.completed
import com.mussonindustrial.embr.snmp.util.extendedBy
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.smi.OID
import org.snmp4j.smi.VariableBinding

class ChildWalker(client: SnmpAgentClient) : OidTraverser<ChildWalker.Walk>(client) {

    fun walk(
        parent: OID,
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

    override fun createRequest(cursor: OID, state: Walk): PDU =
        client.createReadPdu(PDU.GETNEXT).apply { add(VariableBinding(cursor)) }

    override fun priorityOf(state: Walk): RequestPriority = state.priority

    override fun isInScope(oid: OID, state: Walk): Boolean =
        oid.startsWith(state.parent) && oid.size() > state.parent.size()

    override fun recordReachesLimit(binding: VariableBinding, state: Walk): Boolean {
        state.children += binding
        return state.children.size >= state.limit
    }

    override fun cursorAfter(oid: OID, state: Walk): OID? =
        pastSubtreeOf(state.parent, oid[state.parent.size()])

    private fun pastSubtreeOf(parent: OID, childArc: Int): OID? =
        when {
            parent.size() == 0 -> firstOidAfterTopLevelArc(childArc)
            Integer.compareUnsigned(childArc, LAST_SIGNED_ARC) >= 0 -> null
            else -> parent.extendedBy(childArc).extendedBy(LAST_SIGNED_ARC)
        }

    private fun firstOidAfterTopLevelArc(arc: Int): OID? =
        if (arc >= LAST_TOP_LEVEL_ARC) null else OID(intArrayOf(arc + 1, 0))

    private fun firstCursorUnder(parent: OID): OID {
        var cursor = OID(parent)
        while (cursor.size() < MINIMUM_ENCODABLE_ARCS) cursor = cursor.extendedBy(0)
        return cursor
    }

    class Walk(val parent: OID, val priority: RequestPriority, val limit: Int) {
        val children = mutableListOf<VariableBinding>()
    }

    data class Result(val children: List<VariableBinding>, val end: OidTraverser.End)

    private companion object {
        const val LAST_SIGNED_ARC = Int.MAX_VALUE
        const val LAST_TOP_LEVEL_ARC = 2
        const val MINIMUM_ENCODABLE_ARCS = 2
    }
}
