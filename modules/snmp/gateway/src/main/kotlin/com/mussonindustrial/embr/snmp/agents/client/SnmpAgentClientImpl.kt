package com.mussonindustrial.embr.snmp.agents.client

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.agents.capabilities.SnmpAgentBatchLossDiagnosis
import com.mussonindustrial.embr.snmp.agents.capabilities.SnmpAgentCapabilityDiscovery
import com.mussonindustrial.embr.snmp.agents.capabilities.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.capabilities.SnmpAgentRediscovery
import com.mussonindustrial.embr.snmp.agents.connection.SnmpAgentConnection
import com.mussonindustrial.embr.snmp.agents.connection.SnmpAgentReconnectProbe
import com.mussonindustrial.embr.snmp.agents.discovery.OidDiscovery
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentAdaptationLog
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEventBus
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentStateKey
import com.mussonindustrial.embr.snmp.agents.flow.SnmpAgentConcurrency
import com.mussonindustrial.embr.snmp.agents.flow.SnmpAgentLoad
import com.mussonindustrial.embr.snmp.agents.objects.BoundedObjectModel
import com.mussonindustrial.embr.snmp.agents.objects.ObjectModel
import com.mussonindustrial.embr.snmp.agents.reading.OidQuarantine
import com.mussonindustrial.embr.snmp.agents.reading.PduPacker
import com.mussonindustrial.embr.snmp.agents.reading.ReadMergePolicy
import com.mussonindustrial.embr.snmp.agents.reading.SnmpReader
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestUrgency
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentChannel
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentRequestScheduler
import com.mussonindustrial.embr.snmp.agents.transport.SnmpAgentSession
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.agents.values.SnmpWriteResult
import com.mussonindustrial.embr.snmp.agents.walking.ChildWalker
import com.mussonindustrial.embr.snmp.agents.walking.SubtreeWalker
import com.mussonindustrial.embr.snmp.agents.walking.TableReader
import com.mussonindustrial.embr.snmp.agents.writing.SnmpWriter
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.model.OidValue
import com.mussonindustrial.embr.snmp.util.allOf
import java.time.Clock
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ScheduledExecutorService
import org.eclipse.milo.opcua.sdk.server.Lifecycle

class SnmpAgentClientImpl(
    session: SnmpAgentSession,
    val executor: ScheduledExecutorService,
    val clock: Clock,
    val logger: LoggerEx,
    val profile: SnmpAgentProfile = SnmpAgentProfile(),
    val model: ObjectModel = BoundedObjectModel(),
    tuning: SnmpAgentTuning = SnmpAgentTuning(),
) : SnmpAgentClient, SnmpAgentDiagnostics, Lifecycle {
    override val adaptations = SnmpAgentAdaptationLog(clock, logger)
    val events = SnmpAgentEventBus(adaptations)

    val connection = SnmpAgentConnection(clock, tuning.reconnectBackoff)
    private val loadMeter = SnmpAgentLoad(clock)
    private val concurrency =
        SnmpAgentConcurrency(
            clock,
            tuning.initialInFlight,
            tuning.maxInFlight,
            tuning.concurrencyProbeBackoff,
        )

    val quarantine = OidQuarantine(clock)
    private val packer = PduPacker(profile, model)

    val scheduler =
        SnmpAgentRequestScheduler(
            session,
            executor,
            clock,
            logger,
            events,
            connection,
            concurrency,
            ReadMergePolicy(session, packer),
            tuning.minBackgroundInterval,
        )
    private val channel = SnmpAgentChannel(session, scheduler)

    internal val reader = SnmpReader(channel, events, profile, quarantine, packer)
    private val writer = SnmpWriter(channel, model, reader, packer, logger)
    val walker = SubtreeWalker(channel, events, profile)
    val childWalker = ChildWalker(channel, events)
    private val tableReader = TableReader(walker)

    val capabilities = SnmpAgentCapabilityDiscovery(channel, events, logger)
    val discovery = OidDiscovery(capabilities, reader, walker, childWalker, executor, clock, logger)
    private val rediscovery = SnmpAgentRediscovery(capabilities, executor, clock, logger)

    init {
        listOf(
                connection,
                SnmpAgentReconnectProbe(
                    session,
                    executor,
                    connection,
                    events,
                    tuning.reconnectProbe,
                    logger,
                ),
                concurrency,
                loadMeter,
                scheduler,
                profile,
                rediscovery,
                SnmpAgentBatchLossDiagnosis(),
                quarantine,
                model,
                discovery,
            )
            .forEach { events.register(it) }
    }

    override fun read(
        oids: List<Oid>,
        urgency: RequestUrgency,
    ): CompletableFuture<List<OidValue<SnmpResult>>> = reader.get(oids, urgency)

    override fun write(
        writes: List<Pair<Oid, Any?>>,
    ): CompletableFuture<List<OidValue<SnmpWriteResult>>> = writer.set(writes)

    override fun walk(roots: List<Oid>): CompletableFuture<List<OidValue<SnmpResult>>> =
        roots
            .map { walker.walk(SubtreeWalker.Request(it, RequestPriority.INTERACTIVE)) }
            .allOf()
            .thenApply { walks -> walks.flatMap { it.leaves } }

    override fun readTable(
        columns: List<Oid>,
        lowerBoundIndex: Oid?,
        upperBoundIndex: Oid?,
    ): CompletableFuture<List<List<OidValue<SnmpResult>>>> =
        tableReader.read(columns, lowerBoundIndex, upperBoundIndex)

    fun publish(event: SnmpAgentEvent) = events.publish(event)

    override fun startup() = publish(SnmpAgentEvent.AgentStarted)

    override fun shutdown() = rediscovery.shutdown()

    override val connectionState: SnmpAgentConnection.State
        get() = connection.state

    override val load: SnmpAgentLoad.Snapshot
        get() = loadMeter.snapshot(scheduler.maxInFlight)

    override val queuedRequests: Int
        get() = scheduler.queuedCount

    override val mergedRequests: Long
        get() = scheduler.mergedRequests

    override fun stateOf(key: SnmpAgentStateKey): Any? = events.stateOf(key)
}
