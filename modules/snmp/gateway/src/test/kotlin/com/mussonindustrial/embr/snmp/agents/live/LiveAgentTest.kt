package com.mussonindustrial.embr.snmp.agents.live

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.agents.channel.PduSizeDiscovery
import com.mussonindustrial.embr.snmp.agents.channel.SnmpAgentChannel
import com.mussonindustrial.embr.snmp.agents.channel.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.discovery.OidDiscovery
import com.mussonindustrial.embr.snmp.agents.objects.BoundedObjectModel
import com.mussonindustrial.embr.snmp.agents.objects.SnmpResult
import com.mussonindustrial.embr.snmp.agents.requests.get.SnmpReader
import com.mussonindustrial.embr.snmp.agents.requests.set.SnmpWriter
import com.mussonindustrial.embr.snmp.agents.requests.walk.SubtreeWalker
import com.mussonindustrial.embr.snmp.agents.requests.walk.WalkRequest
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentRequestScheduler
import com.mussonindustrial.embr.snmp.model.Snmp4jOid
import com.mussonindustrial.embr.snmp.model.toOid
import com.mussonindustrial.embr.snmp.testing.IF_DESCR
import com.mussonindustrial.embr.snmp.testing.LiveAgentSession
import com.mussonindustrial.embr.snmp.testing.channel
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.time.Clock
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode
import org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UInteger
import org.snmp4j.smi.OID

class LiveAgentTest :
    DescribeSpec(
        {
            val address = LiveAgentSession.configuredAddress
            val executor = Executors.newScheduledThreadPool(2)

            fun channel(): SnmpAgentChannel {
                val session = LiveAgentSession(address!!)
                val logger = LoggerEx.newBuilder().build("live-agent")
                return SnmpAgentChannel(
                    session,
                    SnmpAgentRequestScheduler(session, executor, Clock.systemUTC(), logger),
                    SnmpAgentProfile(session.readTarget.maxSizeRequestPDU),
                    BoundedObjectModel(),
                    logger,
                )
            }

            describe("A live SNMP agent at $address").config(enabled = address != null) {
                it("reads system values as their OPC UA types") {
                    val channel = channel()
                    val sysUpTime = Snmp4jOid("1.3.6.1.2.1.1.3.0")

                    val result =
                        SnmpReader(channel).get(listOf(sysUpTime)).get(10, TimeUnit.SECONDS)

                    channel.model
                        .observe(result.single())
                        .value
                        .value
                        .value
                        .shouldBeInstanceOf<UInteger>()
                }

                it("discovers the largest PDU it will exchange") {
                    val discovery = PduSizeDiscovery(channel())

                    discovery.discoverIfNeeded().get(120, TimeUnit.SECONDS)

                    discovery.isComplete shouldBe true
                }

                it("browses mib-2 as a tree after warming up") {
                    val channel = channel()
                    val discovery = OidDiscovery(channel, SnmpReader(channel), Clock.systemUTC())

                    discovery.warmUp().get(120, TimeUnit.SECONDS)

                    discovery.browse(OID()).shouldNotBeEmpty()
                    discovery.tree.snapshot(OID("1.3.6.1"))?.areChildrenKnown shouldBe true
                    discovery.browse(OID("1.3.6.1.2.1")).map {
                        it.displayName
                    } shouldContain "1"
                }

                it("reads every interface description at once") {
                    val channel = channel()
                    val walk = WalkRequest(OID(IF_DESCR), RequestPriority.INTERACTIVE)
                    val oids =
                        SubtreeWalker(channel).walk(walk).get(30, TimeUnit.SECONDS).leaves.map {
                            it.oid.toOid()
                        }

                    val results = SnmpReader(channel).get(oids).get(30, TimeUnit.SECONDS)

                    oids.shouldNotBeEmpty()
                    results.forEach { it.value.shouldBeInstanceOf<SnmpResult.Value>() }
                }

                it("writes several values in one request").config(
                    enabled = LiveAgentSession.allowsWrites,
                ) {
                    val channel = channel()
                    val writer = SnmpWriter(channel, SnmpReader(channel))
                    val playpen = "1.3.6.1.4.1.8072.9999.9999"

                    val statuses =
                        writer
                            .set(
                                listOf(
                                    Snmp4jOid("$playpen.2.1.0") to 11,
                                    Snmp4jOid("$playpen.2.2.0") to "embr",
                                ),
                            )
                            .get(10, TimeUnit.SECONDS)

                    statuses.map { it.value } shouldBe listOf(StatusCode.GOOD, StatusCode.GOOD)
                }
            }
        },
    )
