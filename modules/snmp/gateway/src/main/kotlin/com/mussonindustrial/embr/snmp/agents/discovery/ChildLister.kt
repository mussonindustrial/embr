package com.mussonindustrial.embr.snmp.agents.discovery

import com.mussonindustrial.embr.snmp.agents.channel.SnmpAgentChannel
import com.mussonindustrial.embr.snmp.agents.objects.toOidResult
import com.mussonindustrial.embr.snmp.agents.requests.walk.OidTraversal
import com.mussonindustrial.embr.snmp.agents.requests.walk.TraversalEnd
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.util.completed
import com.mussonindustrial.embr.snmp.util.extendedBy
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.smi.OID
import org.snmp4j.smi.VariableBinding

class ChildLister(channel: SnmpAgentChannel, private val tree: OidTree) :
    OidTraversal<ChildLister.Listing>(channel) {

    fun listChildren(
        parent: OID,
        priority: RequestPriority,
        afterChildArc: Int? = null,
    ): CompletableFuture<TraversalEnd> {
        val cursor =
            if (afterChildArc == null) firstCursorUnder(parent)
            else pastSubtreeOf(parent, afterChildArc) ?: return completed(TraversalEnd.EXHAUSTED)
        return traverse(cursor, Listing(parent, priority))
    }

    override fun createRequest(cursor: OID, state: Listing): PDU =
        channel.createReadPdu(PDU.GETNEXT).apply { add(VariableBinding(cursor)) }

    override fun priorityOf(state: Listing): RequestPriority = state.priority

    override fun isInScope(oid: OID, state: Listing): Boolean =
        oid.startsWith(state.parent) && oid.size() > state.parent.size()

    override fun recordReachesLimit(binding: VariableBinding, state: Listing): Boolean {
        tree.insertLeaves(listOf(binding.oid))
        channel.model.observe(binding.toOidResult())
        return tree.childCount(state.parent) >= MAX_CHILDREN
    }

    override fun cursorAfter(oid: OID, state: Listing): OID? =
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

    class Listing(val parent: OID, val priority: RequestPriority)

    companion object {
        const val MAX_CHILDREN = 500
        private const val LAST_SIGNED_ARC = Int.MAX_VALUE
        private const val LAST_TOP_LEVEL_ARC = 2
        private const val MINIMUM_ENCODABLE_ARCS = 2
    }
}
