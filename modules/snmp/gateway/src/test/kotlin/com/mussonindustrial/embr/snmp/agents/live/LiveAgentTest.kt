package com.mussonindustrial.embr.snmp.agents.live

import com.inductiveautomation.ignition.common.util.LoggerEx
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentClient
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.discovery.OidDiscovery
import com.mussonindustrial.embr.snmp.agents.objects.BoundedObjectModel
import com.mussonindustrial.embr.snmp.agents.requests.SnmpReader
import com.mussonindustrial.embr.snmp.agents.requests.SnmpResult
import com.mussonindustrial.embr.snmp.agents.requests.SnmpWriter
import com.mussonindustrial.embr.snmp.agents.requests.SubtreeWalker
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentRequestScheduler
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.testing.IF_DESCR
import com.mussonindustrial.embr.snmp.testing.LiveAgentSession
import com.mussonindustrial.embr.snmp.testing.client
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

class LiveAgentTest :
    DescribeSpec(
        {
            val address = LiveAgentSession.configuredAddress
            val executor = Executors.newScheduledThreadPool(2)

            fun client(): SnmpAgentClient {
                val session = LiveAgentSession(address!!)
                val logger = LoggerEx.newBuilder().build("live-agent")
                return SnmpAgentClient(
                    session,
                    SnmpAgentRequestScheduler(session, executor, Clock.systemUTC(), logger),
                    SnmpAgentProfile(),
                    BoundedObjectModel(),
                    logger,
                )
            }

            describe("A live SNMP agent at $address").config(enabled = address != null) {
                it("reads system values as their OPC UA types") {
                    val client = client()
                    val sysUpTime = Oid.parse("1.3.6.1.2.1.1.3.0")

                    val result = SnmpReader(client).get(listOf(sysUpTime)).get(10, TimeUnit.SECONDS)

                    client.model
                        .observe(result.single())
                        .value
                        .value
                        .value
                        .shouldBeInstanceOf<UInteger>()
                }

                it("discovers its capabilities") {
                    val client = client()

                    client.capabilities.discover().get(120, TimeUnit.SECONDS)

                    client.capabilities.isComplete shouldBe true
                    client.profile.supportsGetBulk shouldBe true
                }

                it("browses mib-2 as a tree after warming up") {
                    val client = client()
                    val discovery = OidDiscovery(client, Clock.systemUTC())

                    client.capabilities
                        .discover()
                        .thenCompose { discovery.warmUp() }
                        .get(120, TimeUnit.SECONDS)

                    discovery.browse(Oid.ROOT).shouldNotBeEmpty()
                    discovery.tree.snapshot(Oid.parse("1.3.6.1"))?.areChildrenKnown shouldBe true
                    discovery.browse(Oid.parse("1.3.6.1.2.1")).map {
                        it.displayName
                    } shouldContain "1"
                }

                it("reads every interface description at once, each with its own value") {
                    val client = client()
                    client.capabilities.discover().get(120, TimeUnit.SECONDS)
                    val walk =
                        SubtreeWalker.Request(Oid.parse(IF_DESCR), RequestPriority.INTERACTIVE)
                    val oids =
                        SubtreeWalker(client).walk(walk).get(30, TimeUnit.SECONDS).leaves.map {
                            it.oid
                        }

                    val results = SnmpReader(client).get(oids).get(30, TimeUnit.SECONDS)

                    val alone = oids.map {
                        SnmpReader(client).get(listOf(it)).get(30, TimeUnit.SECONDS)
                    }

                    oids.shouldNotBeEmpty()
                    results.forEach { it.value.shouldBeInstanceOf<SnmpResult.Value>() }
                    results.map { it.value } shouldBe alone.map { it.single().value }
                }

                it("writes several values in one request").config(
                    enabled = LiveAgentSession.allowsWrites,
                ) {
                    val client = client()
                    val writer = SnmpWriter(client, SnmpReader(client))
                    val playpen = "1.3.6.1.4.1.8072.9999.9999"

                    val statuses =
                        writer
                            .set(
                                listOf(
                                    Oid.parse("$playpen.2.1.0") to 11,
                                    Oid.parse("$playpen.2.2.0") to "embr",
                                ),
                            )
                            .get(10, TimeUnit.SECONDS)

                    statuses.map { it.value } shouldBe listOf(StatusCode.GOOD, StatusCode.GOOD)
                }
            }
        },
    )
