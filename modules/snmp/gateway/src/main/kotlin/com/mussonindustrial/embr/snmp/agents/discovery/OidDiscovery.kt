package com.mussonindustrial.embr.snmp.agents.discovery

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentConnection
import com.mussonindustrial.embr.snmp.util.allOf
import com.mussonindustrial.embr.snmp.util.awaitAtMost
import com.mussonindustrial.embr.snmp.util.completed
import java.time.Clock
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import org.eclipse.milo.opcua.sdk.server.Lifecycle
import org.snmp4j.smi.OID

class OidDiscovery(private val client: SnmpAgentClient, private val clock: Clock) : Lifecycle {

    val tree = OidTree(clock)
    private val loader = OidTreeLoader(client, tree)
    private val warmUp = DiscoveryWarmUp(loader, tree, client.reader)
    private val logger = client.logger.createSubLogger(OidDiscovery::class.java)
    private var idleEviction: ScheduledFuture<*>? = null

    val failedLoadCount: Long
        get() = loader.failedLoadCount

    override fun startup() {
        client.connection.addReconnectListener(PrepareOnReconnect())
        idleEviction =
            client.executor.scheduleAtFixedRate(
                { tree.evictIdle(IDLE_EXPIRY) },
                IDLE_EVICTION_INTERVAL.toMinutes(),
                IDLE_EVICTION_INTERVAL.toMinutes(),
                TimeUnit.MINUTES,
            )
        prepare()
    }

    override fun shutdown() {
        idleEviction?.cancel(false)
    }

    fun warmUp(): CompletableFuture<Unit> = warmUp.run()

    private fun prepare() {
        client
            .prepare()
            .thenCompose { warmUp() }
            .whenComplete { _, error ->
                error?.let { logger.warn("Preparing the agent for browsing failed.", it) }
            }
    }

    private inner class PrepareOnReconnect : SnmpAgentConnection.ReconnectListener {
        override fun onReconnected() = prepare()
    }

    fun browse(oid: OID): List<OidTree.Snapshot> {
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

    private fun OidTree.Snapshot.isStale(): Boolean {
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
        val IDLE_EVICTION_INTERVAL: Duration = Duration.ofMinutes(1)
    }
}
