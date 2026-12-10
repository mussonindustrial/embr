package com.mussonindustrial.embr.snmp.agents.discovery

import com.mussonindustrial.embr.snmp.agents.channel.AgentChannel
import com.mussonindustrial.embr.snmp.agents.objects.toOidResult
import com.mussonindustrial.embr.snmp.agents.requests.walk.SubtreeWalker
import com.mussonindustrial.embr.snmp.agents.requests.walk.WalkEnd
import com.mussonindustrial.embr.snmp.agents.requests.walk.WalkRequest
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.util.completed
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import org.snmp4j.smi.OID

class OidTreeLoader(private val channel: AgentChannel, private val tree: OidTree) {

    private val walker = SubtreeWalker(channel)
    private val lister = ChildLister(channel, tree)
    private val loading = ConcurrentHashMap<OID, CompletableFuture<Unit>>()
    private val failedLoads = AtomicLong()

    val failedLoadCount: Long
        get() = failedLoads.get()

    fun load(oid: OID, priority: RequestPriority, leafLimit: Int): CompletableFuture<Unit> =
        startOnce(oid) {
            if (oid.size() < MINIMUM_WALKABLE_ARCS) listChildren(oid, priority)
            else walkThenList(oid, priority, leafLimit)
        }

    fun listChildren(oid: OID, priority: RequestPriority): CompletableFuture<Unit> =
        lister.listChildren(oid, priority).thenApply { end -> finishListing(oid, end) }

    private fun listChildrenAfterWalk(
        oid: OID,
        priority: RequestPriority,
    ): CompletableFuture<Unit> =
        lister.listChildren(oid, priority, tree.lastChildArc(oid)).thenApply { end ->
            finishListing(oid, end)
        }

    private fun walkThenList(
        oid: OID,
        priority: RequestPriority,
        leafLimit: Int,
    ): CompletableFuture<Unit> =
        walker.walk(WalkRequest(oid, priority, leafLimit = leafLimit)).thenCompose { result ->
            result.leaves.forEach { channel.model.observe(it.toOidResult()) }
            val leafOids = result.leaves.map { it.oid }
            when (result.end) {
                WalkEnd.SUBTREE_EXHAUSTED -> {
                    tree.replaceSubtree(oid, leafOids)
                    recordOutcome(oid, hasFailed = false)
                    completed(Unit)
                }
                WalkEnd.LEAF_LIMIT_REACHED -> {
                    tree.insertLeaves(leafOids)
                    tree.markKnownBefore(oid, leafOids.last())
                    listChildrenAfterWalk(oid, priority)
                }
                else -> {
                    tree.insertLeaves(leafOids)
                    recordOutcome(oid, hasFailed = true)
                    completed(Unit)
                }
            }
        }

    private fun finishListing(oid: OID, end: ListingEnd) {
        if (end != ListingEnd.FAILED) tree.markChildrenKnown(oid)
        recordOutcome(oid, hasFailed = end == ListingEnd.FAILED)
    }

    private fun recordOutcome(oid: OID, hasFailed: Boolean) {
        if (hasFailed) failedLoads.incrementAndGet() else tree.markLoaded(oid)
    }

    private fun startOnce(
        oid: OID,
        start: () -> CompletableFuture<Unit>,
    ): CompletableFuture<Unit> {
        val pending = CompletableFuture<Unit>()
        loading.putIfAbsent(oid, pending)?.let {
            return it
        }
        start().whenComplete { _, _ ->
            loading.remove(oid)
            pending.complete(Unit)
        }
        return pending
    }

    private companion object {
        const val MINIMUM_WALKABLE_ARCS = 2
    }
}
