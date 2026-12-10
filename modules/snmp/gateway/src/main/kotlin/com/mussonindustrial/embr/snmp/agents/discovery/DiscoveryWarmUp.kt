package com.mussonindustrial.embr.snmp.agents.discovery

import com.mussonindustrial.embr.snmp.agents.objects.SnmpResult
import com.mussonindustrial.embr.snmp.agents.requests.get.SnmpReader
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.model.toOid
import com.mussonindustrial.embr.snmp.util.completed
import com.mussonindustrial.embr.snmp.util.extendedBy
import java.util.concurrent.CompletableFuture
import org.snmp4j.mp.SnmpConstants
import org.snmp4j.smi.OID

class DiscoveryWarmUp(
    private val loader: OidTreeLoader,
    private val tree: OidTree,
    private val reader: SnmpReader,
) {
    fun run(): CompletableFuture<Unit> =
        TOP_LEVEL_NODES.fold(completed(Unit)) { previous, oid ->
                previous
                    .thenCompose { loader.listChildren(oid, PRIORITY) }
                    .thenApply { tree.markWarm(oid) }
            }
            .thenCompose { loadSubtrees(STANDARD_SUBTREES) }
            .thenCompose { vendorSubtree() }
            .thenCompose { vendor -> loadSubtrees(listOfNotNull(vendor)) }

    private fun loadSubtrees(oids: List<OID>): CompletableFuture<Unit> =
        oids.fold(completed(Unit)) { previous, oid ->
            previous
                .thenCompose { loader.load(oid, PRIORITY, LEAF_LIMIT) }
                .thenApply { tree.markWarm(oid) }
        }

    private fun vendorSubtree(): CompletableFuture<OID?> =
        reader.get(listOf(SnmpConstants.sysObjectID.toOid()), PRIORITY).thenApply { results ->
            val sysObjectId = (results.single().value as? SnmpResult.Value)?.variable as? OID
            sysObjectId
                ?.takeIf { it.startsWith(ENTERPRISES) && it.size() > ENTERPRISES.size() }
                ?.let { ENTERPRISES.extendedBy(it[ENTERPRISES.size()]) }
        }

    private companion object {
        val PRIORITY = RequestPriority.BACKGROUND
        const val LEAF_LIMIT = 256
        val ENTERPRISES = OID("1.3.6.1.4.1")
        val TOP_LEVEL_NODES =
            listOf(OID()) +
                listOf("1", "1.3", "1.3.6", "1.3.6.1", "1.3.6.1.2", "1.3.6.1.4").map { OID(it) }
        val STANDARD_SUBTREES = listOf(OID("1.3.6.1.2.1"), ENTERPRISES)
    }
}
