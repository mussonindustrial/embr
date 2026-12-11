package com.mussonindustrial.embr.snmp.agents.discovery

import com.mussonindustrial.embr.common.cache.LruCache
import com.mussonindustrial.embr.snmp.model.Oid
import java.time.Clock
import java.time.Duration
import java.time.Instant

class OidTree(private val clock: Clock, private val capacity: Int = DEFAULT_CAPACITY) {

    private val root = OidTreeNode(Oid.ROOT, null)
    private val loadedNodes = LruCache<Oid, OidTreeNode>(capacity = Int.MAX_VALUE)

    var size = 0
        @Synchronized get
        private set

    @Synchronized fun snapshot(oid: Oid): Snapshot? = find(oid)?.snapshot()

    @Synchronized fun childCount(oid: Oid): Int = find(oid)?.children?.size ?: 0

    @Synchronized fun lastChildArc(oid: Oid): Int? = find(oid)?.children?.lastEntry()?.key

    @Synchronized
    fun presentedChildren(oid: Oid): List<Snapshot> {
        val node = find(oid) ?: return emptyList()
        recordBrowse(node)
        return node.children.values.map { it.presentedDescendant().snapshot() }
    }

    @Synchronized
    fun childrenAwaitingChildren(oid: Oid): List<Oid> {
        val node = find(oid) ?: return emptyList()
        return node.children.values
            .map { it.expectedPresentedDescendant() }
            .filter { it.needsChildrenToBePresented }
            .map { it.oid }
    }

    @Synchronized
    fun insertLeaves(leaves: List<Oid>) {
        leaves.forEach { nodeAt(it).isLeaf = true }
    }

    @Synchronized
    fun replaceSubtree(subtreeRoot: Oid, leaves: List<Oid>) {
        val node = (if (leaves.isEmpty()) find(subtreeRoot) else nodeAt(subtreeRoot)) ?: return
        val mergeDecisions = node.descendants().associate { it.oid to it.isMergedIntoChild }
        forgetChildren(node)
        insertLeaves(leaves)
        node.descendants().forEach { it.isMergedIntoChild = mergeDecisions[it.oid] }
        (sequenceOf(node) + node.descendants()).forEach { it.areChildrenKnown = true }
    }

    @Synchronized
    fun markKnownBefore(subtreeRoot: Oid, lastLeaf: Oid) {
        find(subtreeRoot)?.let { markKnownBefore(it, lastLeaf) }
    }

    @Synchronized
    fun markChildrenKnown(oid: Oid) {
        find(oid)?.areChildrenKnown = true
    }

    @Synchronized
    fun markLoaded(oid: Oid) {
        val node = find(oid) ?: return
        node.loadedAt = clock.instant()
        loadedNodes[oid] = node
        recordBrowse(node)
        evictToCapacity()
    }

    @Synchronized
    fun markWarm(oid: Oid) {
        find(oid)?.isWarm = true
    }

    @Synchronized
    fun evictIdle(idleFor: Duration) {
        val idleSince = clock.instant().minus(idleFor)
        loadedNodes
            .valuesLeastRecentFirst()
            .filter { it.lastBrowsedAt.isBefore(idleSince) }
            .forEach { if (it.isEvictable) forgetChildren(it) }
    }

    private fun recordBrowse(node: OidTreeNode) {
        node.lastBrowsedAt = clock.instant()
        loadedNodes.markRecentlyUsed(node.oid)
    }

    private fun evictToCapacity() {
        val leastRecentlyUsedFirst = loadedNodes.valuesLeastRecentFirst()
        for (node in leastRecentlyUsedFirst) {
            if (size <= capacity) return
            if (node.isEvictable) forgetChildren(node)
        }
    }

    private fun forgetChildren(node: OidTreeNode) {
        node.descendants().forEach {
            it.isDetached = true
            loadedNodes.remove(it.oid)
            size--
        }
        node.children.clear()
        node.areChildrenKnown = false
        node.loadedAt = null
        loadedNodes.remove(node.oid)
    }

    private fun markKnownBefore(node: OidTreeNode, lastLeaf: Oid) {
        for (child in node.children.values) {
            when {
                lastLeaf.startsWith(child.oid) -> return markKnownBefore(child, lastLeaf)
                child.oid < lastLeaf ->
                    (sequenceOf(child) + child.descendants()).forEach { it.areChildrenKnown = true }
                else -> return
            }
        }
    }

    private fun find(oid: Oid): OidTreeNode? {
        var node = root
        for (arc in oid.toIntArray()) node = node.children[arc] ?: return null
        return node
    }

    private fun nodeAt(oid: Oid): OidTreeNode {
        var node = root
        for (arc in oid.toIntArray()) {
            val parent = node
            node =
                parent.children.getOrPut(arc) {
                    size++
                    OidTreeNode(parent.oid.child(arc), parent)
                }
        }
        return node
    }

    companion object {
        const val DEFAULT_CAPACITY = 20_000
    }

    data class Snapshot(
        val oid: Oid,
        val isFolder: Boolean,
        val areChildrenKnown: Boolean,
        val loadedAt: Instant?,
        val displayName: String,
        val presentedParent: Oid?,
    )
}
