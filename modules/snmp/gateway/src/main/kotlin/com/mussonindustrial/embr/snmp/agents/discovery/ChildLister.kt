package com.mussonindustrial.embr.snmp.agents.discovery

import com.mussonindustrial.embr.snmp.agents.requests.AgentChannel
import com.mussonindustrial.embr.snmp.agents.requests.completed
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.model.extendedBy
import com.mussonindustrial.embr.snmp.model.toOidResult
import java.util.concurrent.CompletableFuture
import org.snmp4j.PDU
import org.snmp4j.smi.OID
import org.snmp4j.smi.VariableBinding

class ChildLister(private val channel: AgentChannel, private val tree: OidTree) {

    fun listChildren(
        parent: OID,
        priority: RequestPriority,
        afterChildArc: Int? = null,
    ): CompletableFuture<ListingEnd> {
        val cursor =
            if (afterChildArc == null) firstCursorUnder(parent)
            else pastSubtreeOf(parent, afterChildArc) ?: return completed(ListingEnd.Complete)
        return step(parent, cursor, priority)
    }

    private fun step(
        parent: OID,
        cursor: OID,
        priority: RequestPriority,
    ): CompletableFuture<ListingEnd> =
        getNext(cursor, priority).thenCompose { response ->
            val binding = response?.variableBindings?.singleOrNull()
            when {
                response == null -> completed(ListingEnd.Failed)
                response.errorStatus == PDU.noSuchName -> completed(ListingEnd.Complete)
                response.errorStatus != PDU.noError || binding == null ->
                    completed(ListingEnd.Failed)
                binding.isException || !binding.isChildLeafOf(parent) ->
                    completed(ListingEnd.Complete)
                binding.oid <= cursor -> completed(ListingEnd.Failed)
                else -> recordChild(parent, binding, priority)
            }
        }

    private fun recordChild(
        parent: OID,
        binding: VariableBinding,
        priority: RequestPriority,
    ): CompletableFuture<ListingEnd> {
        tree.insertLeaves(listOf(binding.oid))
        channel.model.observe(binding.toOidResult())

        if (tree.childCount(parent) >= MAX_CHILDREN) return completed(ListingEnd.Truncated)
        val childArc = binding.oid[parent.size()]
        val next = pastSubtreeOf(parent, childArc) ?: return completed(ListingEnd.Complete)
        return step(parent, next, priority)
    }

    private fun getNext(cursor: OID, priority: RequestPriority): CompletableFuture<PDU?> {
        val request = channel.createReadPdu(PDU.GETNEXT).apply { add(VariableBinding(cursor)) }
        return channel.send(request, channel.readTarget, priority)
    }

    private fun VariableBinding.isChildLeafOf(parent: OID): Boolean =
        oid.startsWith(parent) && oid.size() > parent.size()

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

    companion object {
        const val MAX_CHILDREN = 500
        private const val LAST_SIGNED_ARC = Int.MAX_VALUE
        private const val LAST_TOP_LEVEL_ARC = 2
        private const val MINIMUM_ENCODABLE_ARCS = 2
    }
}

enum class ListingEnd {
    Complete,
    Truncated,
    Failed,
}
