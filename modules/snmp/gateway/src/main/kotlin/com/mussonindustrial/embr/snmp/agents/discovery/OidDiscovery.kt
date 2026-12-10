package com.mussonindustrial.embr.snmp.agents.discovery

import com.mussonindustrial.embr.snmp.agents.requests.AgentChannel
import com.mussonindustrial.embr.snmp.agents.requests.SnmpReader
import com.mussonindustrial.embr.snmp.agents.requests.allOf
import com.mussonindustrial.embr.snmp.agents.requests.awaitAtMost
import com.mussonindustrial.embr.snmp.agents.requests.completed
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import java.time.Clock
import java.time.Duration
import java.util.concurrent.CompletableFuture
import org.snmp4j.smi.OID

class OidDiscovery(channel: AgentChannel, reader: SnmpReader, private val clock: Clock) {

    val tree = OidTree(clock)
    private val loader = OidTreeLoader(channel, tree)
    private val warmUp = DiscoveryWarmUp(loader, tree, reader)

    val failedLoadCount: Long
        get() = loader.failedLoadCount

    fun warmUp(): CompletableFuture<Unit> = warmUp.run()

    fun forgetIdleSubtrees() = tree.evictIdle(IDLE_EXPIRY)

    fun browse(oid: OID): List<PresentedChild> {
        prepareToBrowse(listOf(oid))
        return tree.presentedChildren(oid)
    }

    fun prepareToBrowse(oids: List<OID>) {
        oids.map { prepareFolder(it) }.allOf().awaitAtMost(BROWSE_WAIT)
    }

    private fun prepareFolder(oid: OID): CompletableFuture<Unit> {
        val snapshot = tree.snapshot(oid)
        if (snapshot != null && !snapshot.isFolder) return completed(Unit)
        if (snapshot?.areChildrenKnown == true) {
            if (snapshot.isStale()) loader.load(oid, RequestPriority.BACKGROUND, BROWSE_LEAF_LIMIT)
            return loadChildrenNeededToPresent(oid, MAX_CHAIN_LOADING_ROUNDS)
        }
        return loader.load(oid, RequestPriority.BROWSE, BROWSE_LEAF_LIMIT).thenCompose {
            loadChildrenNeededToPresent(oid, MAX_CHAIN_LOADING_ROUNDS)
        }
    }

    private fun loadChildrenNeededToPresent(oid: OID, roundsLeft: Int): CompletableFuture<Unit> {
        val awaiting = tree.childrenAwaitingChildren(oid).take(CHILDREN_LOADED_PER_ROUND)
        if (awaiting.isEmpty() || roundsLeft == 0) return completed(Unit)
        return awaiting
            .map { loader.load(it, RequestPriority.BROWSE, CHILD_LEAF_LIMIT) }
            .allOf()
            .thenCompose { loadChildrenNeededToPresent(oid, roundsLeft - 1) }
    }

    private fun OidTreeSnapshot.isStale(): Boolean {
        val loaded = loadedAt ?: return false
        return loaded.plus(STALE_AFTER).isBefore(clock.instant())
    }

    companion object {
        const val BROWSE_LEAF_LIMIT = 256
        const val CHILD_LEAF_LIMIT = 64
        const val CHILDREN_LOADED_PER_ROUND = 32
        const val MAX_CHAIN_LOADING_ROUNDS = 3
        val BROWSE_WAIT: Duration = Duration.ofSeconds(10)
        val STALE_AFTER: Duration = Duration.ofMinutes(5)
        val IDLE_EXPIRY: Duration = Duration.ofMinutes(30)
    }
}
