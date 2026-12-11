package com.mussonindustrial.embr.snmp.testing

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.objects.BoundedObjectModel
import com.mussonindustrial.embr.snmp.agents.objects.ObjectModel
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentRequestScheduler
import java.time.Clock
import java.time.Duration
import java.util.concurrent.Executors
import org.snmp4j.smi.OID
import org.snmp4j.smi.OctetString

private val testExecutor = Executors.newScheduledThreadPool(4)

val FAST_SCHEDULER_LIMITS =
    SnmpAgentRequestScheduler.Limits(minBackgroundInterval = Duration.ofMillis(1))

val TEST_LOGGER: LoggerEx = LoggerEx.newBuilder().build("test")

fun FakeAgent.client(
    model: ObjectModel = BoundedObjectModel(),
    profile: SnmpAgentProfile = openProfile(),
    limits: SnmpAgentRequestScheduler.Limits = FAST_SCHEDULER_LIMITS,
    clock: Clock = Clock.systemUTC(),
): SnmpAgentClient =
    SnmpAgentClient(
        this,
        SnmpAgentRequestScheduler(this, testExecutor, clock, TEST_LOGGER, limits),
        profile,
        model,
        TEST_LOGGER,
    )

fun FakeAgent.startingProfile(): SnmpAgentProfile = SnmpAgentProfile()

fun FakeAgent.openProfile(): SnmpAgentProfile =
    startingProfile().apply {
        use(
            SnmpAgentProfile.Capabilities(
                OPEN_PDU_SIZE,
                OPEN_PDU_SIZE,
                SnmpAgentProfile.UNLIMITED_BINDINGS,
                supportsGetBulk = true,
                SnmpAgentProfile.MAX_BULK_REPETITIONS,
            ),
        )
    }

const val OPEN_PDU_SIZE = 1400

fun FakeAgent.withPortDescriptions(count: Int, length: Int = 400): List<String> =
    (1..count).map { index ->
        val oid = "1.3.6.1.4.1.8072.9999.9999.3.$index.0"
        mib[OID(oid)] = OctetString("port-$index-" + "x".repeat(length))
        oid
    }
