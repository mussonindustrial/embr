package com.mussonindustrial.embr.snmp.agents.client

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.agents.objects.ObjectModel
import com.mussonindustrial.embr.snmp.agents.objects.toOidResult
import com.mussonindustrial.embr.snmp.agents.requests.get.SnmpReader
import com.mussonindustrial.embr.snmp.agents.requests.set.SnmpWriter
import com.mussonindustrial.embr.snmp.agents.requests.walk.SubtreeWalker
import com.mussonindustrial.embr.snmp.agents.requests.walk.TableReader
import com.mussonindustrial.embr.snmp.agents.requests.walk.WalkRequest
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentConnection
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentRequestScheduler
import com.mussonindustrial.embr.snmp.agents.session.SnmpAgentSession
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.model.toSnmp4j
import com.mussonindustrial.embr.snmp.util.allOf
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ScheduledExecutorService
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode
import org.snmp4j.PDU
import org.snmp4j.Target
import org.snmp4j.smi.Address

class SnmpAgentClient(
    val session: SnmpAgentSession,
    val scheduler: SnmpAgentRequestScheduler,
    val profile: SnmpAgentProfile,
    val model: ObjectModel,
    val logger: LoggerEx,
) {
    val reader by lazy { SnmpReader(this) }
    private val writer by lazy { SnmpWriter(this, reader) }
    private val walker by lazy { SubtreeWalker(this) }
    private val tableReader by lazy { TableReader(walker) }
    private val pduSizeDiscovery by lazy { PduSizeDiscovery(this) }

    val readTarget: Target<Address>
        get() = session.readTarget

    val connection: SnmpAgentConnection
        get() = scheduler.connection

    val executor: ScheduledExecutorService
        get() = scheduler.executor

    fun createReadPdu(type: Int): PDU = session.createPdu(session.readTarget, type)

    fun send(
        request: PDU,
        target: Target<Address>,
        priority: RequestPriority,
        mayGoUnanswered: Boolean = false,
    ): CompletableFuture<PDU?> = scheduler.send(request, target, priority, mayGoUnanswered)

    fun read(oids: List<Oid>): CompletableFuture<List<OidValue<DataValue>>> =
        reader.get(oids).thenApply { results -> results.map { model.observe(it) } }

    fun write(writes: List<Pair<Oid, Any?>>): CompletableFuture<List<OidValue<StatusCode>>> =
        writer.set(writes)

    fun walk(roots: List<Oid>): CompletableFuture<List<OidValue<DataValue>>> =
        roots
            .map { walker.walk(WalkRequest(it.toSnmp4j(), RequestPriority.INTERACTIVE)) }
            .allOf()
            .thenApply { walks ->
                walks.flatMap { it.leaves }.map { model.observe(it.toOidResult()) }
            }

    fun readTable(
        columns: List<Oid>,
        lowerBoundIndex: Oid?,
        upperBoundIndex: Oid?,
    ): CompletableFuture<List<List<OidValue<DataValue>>>> =
        tableReader.read(columns, lowerBoundIndex, upperBoundIndex).thenApply { rows ->
            rows.map { row -> row.map { model.observe(it) } }
        }

    fun prepare(): CompletableFuture<Unit> = pduSizeDiscovery.discoverIfNeeded()
}
