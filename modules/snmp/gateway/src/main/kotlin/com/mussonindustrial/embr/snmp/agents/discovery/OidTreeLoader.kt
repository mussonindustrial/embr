package com.mussonindustrial.embr.snmp.agents.discovery

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.requests.ChildWalker
import com.mussonindustrial.embr.snmp.agents.requests.OidTraverser
import com.mussonindustrial.embr.snmp.agents.requests.SubtreeWalker
import com.mussonindustrial.embr.snmp.agents.requests.toOidResult
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.util.completed
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import org.snmp4j.smi.OID

class OidTreeLoader(private val client: SnmpAgentClient, private val tree: OidTree) {

    private val walker = SubtreeWalker(client)
    private val childWalker = ChildWalker(client)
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
        walkChildren(oid, priority, afterChildArc = null)

    private fun walkChildren(
        oid: OID,
        priority: RequestPriority,
        afterChildArc: Int?,
    ): CompletableFuture<Unit> {
        val limit = MAX_CHILDREN - tree.childCount(oid)
        return childWalker.walk(oid, priority, limit, afterChildArc).thenApply { result ->
            tree.insertLeaves(result.children.map { it.oid })
            result.children.forEach { client.model.observe(it.toOidResult()) }
            finishListing(oid, result.end)
        }
    }

    private fun walkThenList(
        oid: OID,
        priority: RequestPriority,
        leafLimit: Int,
    ): CompletableFuture<Unit> =
        walker.walk(SubtreeWalker.Request(oid, priority, leafLimit = leafLimit)).thenCompose {
            result ->
            result.leaves.forEach { client.model.observe(it.toOidResult()) }
            val leafOids = result.leaves.map { it.oid }
            when (result.end) {
                OidTraverser.End.EXHAUSTED -> {
                    tree.replaceSubtree(oid, leafOids)
                    recordOutcome(oid, hasFailed = false)
                    completed(Unit)
                }
                OidTraverser.End.LIMIT_REACHED -> {
                    tree.insertLeaves(leafOids)
                    tree.markKnownBefore(oid, leafOids.last())
                    walkChildren(oid, priority, tree.lastChildArc(oid))
                }
                else -> {
                    tree.insertLeaves(leafOids)
                    recordOutcome(oid, hasFailed = true)
                    completed(Unit)
                }
            }
        }

    private fun finishListing(oid: OID, end: OidTraverser.End) {
        if (!end.isFailure) tree.markChildrenKnown(oid)
        recordOutcome(oid, hasFailed = end.isFailure)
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

    companion object {
        const val MAX_CHILDREN = 500
        private const val MINIMUM_WALKABLE_ARCS = 2
    }
}
