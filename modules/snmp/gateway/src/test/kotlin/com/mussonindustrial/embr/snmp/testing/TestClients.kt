package com.mussonindustrial.embr.snmp.testing

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.agents.capabilities.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClientImpl
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentTuning
import com.mussonindustrial.embr.snmp.agents.connection.SnmpAgentConnection
import com.mussonindustrial.embr.snmp.agents.connection.SnmpAgentReconnectProbe
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentAdaptationLog
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEventBus
import com.mussonindustrial.embr.snmp.agents.flow.SnmpAgentConcurrency
import com.mussonindustrial.embr.snmp.agents.objects.BoundedObjectModel
import com.mussonindustrial.embr.snmp.agents.objects.ObjectModel
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestMergePolicy
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentRequestScheduler
import java.time.Clock
import java.time.Duration
import java.util.concurrent.Executors
import org.snmp4j.smi.OID
import org.snmp4j.smi.OctetString

private val testExecutor = Executors.newScheduledThreadPool(4)

val FAST_TUNING = SnmpAgentTuning(minBackgroundInterval = Duration.ofMillis(1))

val TEST_LOGGER: LoggerEx = LoggerEx.newBuilder().build("test")

fun FakeAgent.client(
    model: ObjectModel = BoundedObjectModel(),
    profile: SnmpAgentProfile = openProfile(),
    tuning: SnmpAgentTuning = FAST_TUNING,
    clock: Clock = Clock.systemUTC(),
): SnmpAgentClientImpl =
    SnmpAgentClientImpl(this, testExecutor, clock, TEST_LOGGER, profile, model, tuning)

fun FakeAgent.scheduler(
    tuning: SnmpAgentTuning = SnmpAgentTuning(),
    mergePolicy: RequestMergePolicy? = null,
    clock: Clock = Clock.systemUTC(),
): SnmpAgentRequestScheduler {
    val events = SnmpAgentEventBus(SnmpAgentAdaptationLog(clock, TEST_LOGGER))
    val connection = SnmpAgentConnection(clock, tuning.reconnectBackoff)
    val concurrency =
        SnmpAgentConcurrency(
            clock,
            tuning.initialInFlight,
            tuning.maxInFlight,
            tuning.concurrencyProbeBackoff,
        )
    val scheduler =
        SnmpAgentRequestScheduler(
            this,
            testExecutor,
            clock,
            TEST_LOGGER,
            events,
            connection,
            concurrency,
            mergePolicy,
            tuning.minBackgroundInterval,
        )
    val probe =
        SnmpAgentReconnectProbe(
            this,
            testExecutor,
            connection,
            events,
            tuning.reconnectProbe,
            TEST_LOGGER,
        )
    listOf(connection, probe, concurrency, scheduler).forEach { events.register(it) }
    return scheduler
}

fun FakeAgent.startingProfile(): SnmpAgentProfile = SnmpAgentProfile()

fun FakeAgent.openProfile(): SnmpAgentProfile =
    SnmpAgentProfile(
        SnmpAgentProfile.Capabilities(
            OPEN_PDU_SIZE,
            OPEN_PDU_SIZE,
            SnmpAgentProfile.UNLIMITED_BINDINGS,
            supportsGetBulk = true,
            SnmpAgentProfile.MAX_BULK_REPETITIONS,
        ),
    )

const val OPEN_PDU_SIZE = 1400

fun FakeAgent.withPortDescriptions(count: Int, length: Int = 400): List<String> =
    (1..count).map { index ->
        val oid = "1.3.6.1.4.1.8072.9999.9999.3.$index.0"
        mib[OID(oid)] = OctetString("port-$index-" + "x".repeat(length))
        oid
    }
