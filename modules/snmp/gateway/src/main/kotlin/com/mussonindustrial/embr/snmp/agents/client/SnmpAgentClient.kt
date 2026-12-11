package com.mussonindustrial.embr.snmp.agents.client

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentAdaptation
import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation
import com.mussonindustrial.embr.snmp.agents.context.SnmpAgentSession
import com.mussonindustrial.embr.snmp.agents.objects.ObjectModel
import com.mussonindustrial.embr.snmp.agents.requests.CapabilityDiscovery
import com.mussonindustrial.embr.snmp.agents.requests.OidQuarantine
import com.mussonindustrial.embr.snmp.agents.requests.PduPacker
import com.mussonindustrial.embr.snmp.agents.requests.ReadMergePolicy
import com.mussonindustrial.embr.snmp.agents.requests.SnmpReader
import com.mussonindustrial.embr.snmp.agents.requests.SnmpWriter
import com.mussonindustrial.embr.snmp.agents.requests.SubtreeWalker
import com.mussonindustrial.embr.snmp.agents.requests.TableReader
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestOutcome
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestUrgency
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentConnection
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentRequestScheduler
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.util.allOf
import com.mussonindustrial.embr.snmp.util.toSnmp4j
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ScheduledExecutorService
import org.eclipse.milo.opcua.sdk.server.Lifecycle
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode
import org.snmp4j.PDU
import org.snmp4j.Target
import org.snmp4j.smi.Address
import org.snmp4j.smi.VariableBinding

class SnmpAgentClient(
    val session: SnmpAgentSession,
    val scheduler: SnmpAgentRequestScheduler,
    val profile: SnmpAgentProfile,
    val model: ObjectModel,
    val logger: LoggerEx,
) : Lifecycle {
    val reader by lazy { SnmpReader(this) }
    private val writer by lazy { SnmpWriter(this, reader) }
    private val walker by lazy { SubtreeWalker(this) }
    private val tableReader by lazy { TableReader(walker) }
    val capabilities = CapabilityDiscovery(this)
    val quarantine = OidQuarantine(scheduler.clock)
    val adaptation = SnmpAgentAdaptation(this)

    init {
        scheduler.mergePolicy = ReadMergePolicy(this)
    }

    val readTarget: Target<Address>
        get() = session.readTarget

    val connection: SnmpAgentConnection
        get() = scheduler.connection

    val executor: ScheduledExecutorService
        get() = scheduler.executor

    val packer = PduPacker(profile, model)

    fun createReadPdu(type: Int, oids: List<Oid> = emptyList(), maxRepetitions: Int = 1): PDU =
        session.createPdu(session.readTarget, type).apply {
            oids.forEach { add(VariableBinding(it.toSnmp4j())) }
            if (type == PDU.GETBULK) this.maxRepetitions = maxRepetitions
        }

    fun probe(request: PDU): CompletableFuture<RequestOutcome> =
        send(
            request,
            readTarget.duplicate().apply { retries = 0 },
            RequestPriority.DISCOVERY,
            isTentative = true,
        )

    fun send(
        request: PDU,
        target: Target<Address>,
        priority: RequestPriority,
        isTentative: Boolean = false,
    ): CompletableFuture<RequestOutcome> =
        scheduler.send(request, target, RequestUrgency(priority), isTentative)

    fun send(
        request: PDU,
        target: Target<Address>,
        urgency: RequestUrgency,
        isTentative: Boolean,
        isMergeable: Boolean = false,
    ): CompletableFuture<RequestOutcome> =
        scheduler.send(request, target, urgency, isTentative, isMergeable)

    fun read(
        oids: List<Oid>,
        urgency: RequestUrgency = RequestUrgency.INTERACTIVE,
    ): CompletableFuture<List<OidValue<DataValue>>> =
        reader.get(oids, urgency).thenApply { results -> results.map { model.observe(it) } }

    fun write(writes: List<Pair<Oid, Any?>>): CompletableFuture<List<OidValue<StatusCode>>> =
        writer.set(writes)

    fun walk(roots: List<Oid>): CompletableFuture<List<OidValue<DataValue>>> =
        roots
            .map { walker.walk(SubtreeWalker.Request(it, RequestPriority.INTERACTIVE)) }
            .allOf()
            .thenApply { walks ->
                walks.flatMap { it.leaves }.map { model.observe(it) }
            }

    fun readTable(
        columns: List<Oid>,
        lowerBoundIndex: Oid?,
        upperBoundIndex: Oid?,
    ): CompletableFuture<List<List<OidValue<DataValue>>>> =
        tableReader.read(columns, lowerBoundIndex, upperBoundIndex).thenApply { rows ->
            rows.map { row -> row.map { model.observe(it) } }
        }

    override fun startup() = adaptation.observe(SnmpAgentObservation.AgentStarted)

    override fun shutdown() = adaptation.shutdown()
}
