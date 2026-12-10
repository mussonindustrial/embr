package com.mussonindustrial.embr.snmp.testing

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.agents.channel.SnmpAgentChannel
import com.mussonindustrial.embr.snmp.agents.channel.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.objects.BoundedObjectModel
import com.mussonindustrial.embr.snmp.agents.objects.ObjectModel
import com.mussonindustrial.embr.snmp.agents.scheduling.SchedulerLimits
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentRequestScheduler
import java.time.Clock
import java.time.Duration
import java.util.concurrent.Executors
import org.snmp4j.smi.OID
import org.snmp4j.smi.OctetString

private val testExecutor = Executors.newScheduledThreadPool(4)

val FAST_SCHEDULER_LIMITS = SchedulerLimits(minBackgroundInterval = Duration.ofMillis(1))

val TEST_LOGGER: LoggerEx = LoggerEx.newBuilder().build("test")

fun FakeAgent.channel(
    model: ObjectModel = BoundedObjectModel(),
    profile: SnmpAgentProfile = SnmpAgentProfile(readTarget.maxSizeRequestPDU),
    limits: SchedulerLimits = FAST_SCHEDULER_LIMITS,
): SnmpAgentChannel =
    SnmpAgentChannel(
        this,
        SnmpAgentRequestScheduler(this, testExecutor, Clock.systemUTC(), TEST_LOGGER, limits),
        profile,
        model,
        TEST_LOGGER,
    )

fun FakeAgent.withPortDescriptions(count: Int, length: Int = 400): List<String> =
    (1..count).map { index ->
        val oid = "1.3.6.1.4.1.8072.9999.9999.3.$index.0"
        mib[OID(oid)] = OctetString("port-$index-" + "x".repeat(length))
        oid
    }
