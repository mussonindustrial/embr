package com.mussonindustrial.embr.snmp.agents.discovery

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.requests.SnmpResult
import com.mussonindustrial.embr.snmp.agents.requests.SnmpValue
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestUrgency
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentConnection
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.WellKnownOids
import com.mussonindustrial.embr.snmp.util.allOf
import com.mussonindustrial.embr.snmp.util.awaitAtMost
import com.mussonindustrial.embr.snmp.util.completed
import java.time.Clock
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import org.eclipse.milo.opcua.sdk.server.Lifecycle

class OidDiscovery(private val client: SnmpAgentClient, private val clock: Clock) : Lifecycle {

    val tree = OidTree(clock)
    private val loader = OidTreeLoader(client, tree)
    private val logger = client.logger.createSubLogger(OidDiscovery::class.java)
    private var idleEviction: ScheduledFuture<*>? = null

    val failedLoadCount: Long
        get() = loader.failedLoadCount

    override fun startup() {
        client.connection.addReconnectListener(WarmUpOnReconnect())
        idleEviction =
            client.executor.scheduleAtFixedRate(
                { tree.evictIdle(IDLE_EXPIRY) },
                IDLE_EVICTION_INTERVAL.toMinutes(),
                IDLE_EVICTION_INTERVAL.toMinutes(),
                TimeUnit.MINUTES,
            )
        warmUpAfter(client.capabilities.discover())
    }

    override fun shutdown() {
        idleEviction?.cancel(false)
    }

    fun warmUp(): CompletableFuture<Unit> =
        warmLevel(listOf(Oid.ROOT), WARM_UP_FOLDER_BUDGET)
            .thenCompose { vendorSubtree() }
            .thenCompose { vendor -> vendor?.let { prepareWarmFolder(it) } ?: completed(Unit) }

    private fun warmLevel(folders: List<Oid>, budget: Int): CompletableFuture<Unit> {
        val level = folders.take(budget)
        if (level.isEmpty()) return completed(Unit)
        return level
            .map { prepareWarmFolder(it) }
            .allOf()
            .thenCompose {
                warmLevel(level.flatMap { presentedFolders(it) }, budget - level.size)
            }
    }

    private fun warmUpAfter(discovery: CompletableFuture<Unit>) {
        discovery
            .thenCompose { warmUp() }
            .whenComplete { _, error ->
                error?.let { logger.warn("Preparing the agent for browsing failed.", it) }
            }
    }

    private inner class WarmUpOnReconnect : SnmpAgentConnection.ReconnectListener {
        override fun onReconnected() = warmUpAfter(client.capabilities.discover())
    }

    fun browse(oid: Oid): List<OidTree.Snapshot> {
        prepareToBrowse(listOf(oid))
        return tree.presentedChildren(oid)
    }

    fun prepareToBrowse(oids: List<Oid>) {
        oids.map { prepareFolder(it, RequestPriority.BROWSE) }.allOf().awaitAtMost(BROWSE_WAIT)
    }

    private fun prepareFolder(oid: Oid, priority: RequestPriority): CompletableFuture<Unit> {
        val snapshot = tree.snapshot(oid)
        if (snapshot != null && !snapshot.isFolder) return completed(Unit)
        if (snapshot?.areChildrenKnown == true) {
            if (snapshot.isStale()) loader.load(oid, RequestPriority.BACKGROUND, BROWSE_LEAF_LIMIT)
            return loadChildrenNeededToPresent(oid, priority, MAX_CHAIN_LOADING_ROUNDS)
        }
        return loader.load(oid, priority, BROWSE_LEAF_LIMIT).thenCompose {
            loadChildrenNeededToPresent(oid, priority, MAX_CHAIN_LOADING_ROUNDS)
        }
    }

    private fun loadChildrenNeededToPresent(
        oid: Oid,
        priority: RequestPriority,
        roundsLeft: Int,
    ): CompletableFuture<Unit> {
        val awaiting = tree.childrenAwaitingChildren(oid).take(CHILDREN_LOADED_PER_ROUND)
        if (awaiting.isEmpty() || roundsLeft == 0) return completed(Unit)
        return awaiting
            .map { loader.load(it, priority, CHILD_LEAF_LIMIT) }
            .allOf()
            .thenCompose { loadChildrenNeededToPresent(oid, priority, roundsLeft - 1) }
    }

    private fun prepareWarmFolder(oid: Oid): CompletableFuture<Unit> =
        prepareFolder(oid, WARM_UP_PRIORITY).thenApply { tree.markWarm(oid) }

    private fun presentedFolders(oid: Oid): List<Oid> =
        tree.presentedChildren(oid).filter { it.isFolder }.map { it.oid }

    private fun vendorSubtree(): CompletableFuture<Oid?> =
        client.reader
            .get(listOf(WellKnownOids.SYS_OBJECT_ID), RequestUrgency(WARM_UP_PRIORITY))
            .thenApply { results ->
                val observed = results.single().value as? SnmpResult.Value
                val sysObjectId = (observed?.value as? SnmpValue.ObjectIdentifier)?.value
                sysObjectId
                    ?.takeIf {
                        it.startsWith(WellKnownOids.ENTERPRISES) &&
                            it.size > WellKnownOids.ENTERPRISES.size
                    }
                    ?.let { WellKnownOids.ENTERPRISES.child(it[WellKnownOids.ENTERPRISES.size]) }
            }

    private fun OidTree.Snapshot.isStale(): Boolean {
        val loaded = loadedAt ?: return false
        return loaded.plus(STALE_AFTER).isBefore(clock.instant())
    }

    companion object {
        const val BROWSE_LEAF_LIMIT = 256
        val WARM_UP_PRIORITY = RequestPriority.BACKGROUND
        const val WARM_UP_FOLDER_BUDGET = 24
        const val CHILD_LEAF_LIMIT = 64
        const val CHILDREN_LOADED_PER_ROUND = 32
        const val MAX_CHAIN_LOADING_ROUNDS = 3
        val BROWSE_WAIT: Duration = Duration.ofSeconds(10)
        val STALE_AFTER: Duration = Duration.ofMinutes(5)
        val IDLE_EXPIRY: Duration = Duration.ofMinutes(30)
        val IDLE_EVICTION_INTERVAL: Duration = Duration.ofMinutes(1)
    }
}
