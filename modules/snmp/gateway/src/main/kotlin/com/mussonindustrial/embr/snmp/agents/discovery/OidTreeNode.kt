package com.mussonindustrial.embr.snmp.agents.discovery

import com.mussonindustrial.embr.snmp.model.arcsAfter
import java.time.Instant
import java.util.TreeMap
import org.snmp4j.smi.OID

class OidTreeNode internal constructor(val oid: OID, val parent: OidTreeNode?) {
    internal val children = TreeMap<Int, OidTreeNode>(Integer::compareUnsigned)
    internal var isLeaf = false
    internal var areChildrenKnown = false
    internal var isMergedIntoChild: Boolean? = null
    internal var isWarm = false
    internal var isDetached = false
    internal var loadedAt: Instant? = null
    internal var lastBrowsedAt: Instant = Instant.MIN

    internal val isRoot: Boolean
        get() = parent == null

    internal val isEvictable: Boolean
        get() = !isRoot && !isWarm && !isDetached

    internal val isFolder: Boolean
        get() = !isLeaf || children.isNotEmpty()

    internal val isSingleChildChain: Boolean
        get() = areChildrenKnown && !isLeaf && children.size == 1

    internal val needsChildrenToBePresented: Boolean
        get() = !isLeaf && !areChildrenKnown && isMergedIntoChild != false

    private val isPresentedMerged: Boolean
        get() = isMergedIntoChild == true && children.size == 1

    internal fun presentedDescendant(): OidTreeNode {
        var node = this
        while (node.decideMergeIntoChild()) node = node.onlyChild()
        return node
    }

    internal fun expectedPresentedDescendant(): OidTreeNode {
        var node = this
        while (node.wouldMergeIntoChild()) node = node.onlyChild()
        return node
    }

    internal fun presentedParent(): OidTreeNode? {
        var ancestor = parent ?: return null
        while (!ancestor.isRoot && ancestor.isPresentedMerged) ancestor = ancestor.parent!!
        return ancestor
    }

    private fun decideMergeIntoChild(): Boolean {
        if (isMergedIntoChild == null) isMergedIntoChild = isSingleChildChain
        return isPresentedMerged
    }

    private fun wouldMergeIntoChild(): Boolean =
        (isMergedIntoChild ?: isSingleChildChain) && children.size == 1

    private fun onlyChild(): OidTreeNode = children.firstEntry().value

    internal fun displayName(): String {
        val presentedParent = presentedParent() ?: return oid.toDottedString()
        return oid.arcsAfter(presentedParent.oid).toDottedString()
    }

    internal fun descendants(): Sequence<OidTreeNode> =
        children.values.asSequence().flatMap { sequenceOf(it) + it.descendants() }

    internal fun snapshot() =
        OidTreeSnapshot(
            oid = oid,
            isFolder = isFolder,
            areChildrenKnown = areChildrenKnown,
            loadedAt = loadedAt,
            displayName = displayName(),
            presentedParent = presentedParent()?.oid,
        )
}

data class OidTreeSnapshot(
    val oid: OID,
    val isFolder: Boolean,
    val areChildrenKnown: Boolean,
    val loadedAt: Instant?,
    val displayName: String,
    val presentedParent: OID?,
)

data class PresentedChild(val oid: OID, val displayName: String, val isFolder: Boolean)
