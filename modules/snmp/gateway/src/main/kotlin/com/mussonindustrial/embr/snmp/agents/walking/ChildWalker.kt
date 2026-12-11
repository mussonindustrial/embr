package com.mussonindustrial.embr.snmp.agents.walking

import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ValuesRead
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEventBus
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentChannel
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.util.completed
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU

class ChildWalker(
    private val channel: SnmpAgentChannel,
    private val events: SnmpAgentEventBus,
) {
    private val traverser = OidTraverser(channel)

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
        return traverser.traverse(cursor, walk).thenApply { end ->
            events.publish(ValuesRead(walk.children))
            Result(walk.children, end)
        }
    }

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

    private inner class Walk(
        val parent: Oid,
        override val priority: RequestPriority,
        val limit: Int,
    ) : OidTraversal {
        val children = mutableListOf<OidValue<SnmpResult>>()

        override fun requestAt(cursor: Oid): PDU =
            channel.createReadPdu(PDU.GETNEXT, listOf(cursor))

        override fun isInScope(oid: Oid): Boolean = oid.startsWith(parent) && oid.size > parent.size

        override fun recordReachesLimit(result: OidValue<SnmpResult>): Boolean {
            children += result
            return children.size >= limit
        }

        override fun cursorAfter(oid: Oid): Oid? = pastSubtreeOf(parent, oid[parent.size])
    }

    data class Result(val children: List<OidValue<SnmpResult>>, val end: OidTraverser.End)

    private companion object {
        const val LAST_SIGNED_ARC = Int.MAX_VALUE
        const val LAST_TOP_LEVEL_ARC = 2
        const val MINIMUM_ENCODABLE_ARCS = 2
    }
}
