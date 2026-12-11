package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.testing.FakeAgent
import com.mussonindustrial.embr.snmp.testing.FakeAgentResponder
import com.mussonindustrial.embr.snmp.testing.IF_DESCR
import com.mussonindustrial.embr.snmp.testing.SYSTEM
import com.mussonindustrial.embr.snmp.testing.client
import com.mussonindustrial.embr.snmp.testing.startingProfile
import com.mussonindustrial.embr.snmp.testing.withInterfaceTable
import com.mussonindustrial.embr.snmp.testing.withSystemGroup
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import java.util.concurrent.TimeUnit
import org.snmp4j.PDU
import org.snmp4j.mp.SnmpConstants

class SubtreeWalkerTest :
    DescribeSpec(
        {
            fun ifDescrRequest() =
                SubtreeWalker.Request(Oid.parse(IF_DESCR), RequestPriority.INTERACTIVE)

            fun FakeAgent.walk(request: SubtreeWalker.Request): SubtreeWalker.Result =
                SubtreeWalker(client()).walk(request).get(10, TimeUnit.SECONDS)

            describe("SubtreeWalker") {
                it("returns every leaf of the subtree and nothing beyond it") {
                    val agent = FakeAgent().withSystemGroup().withInterfaceTable(rows = 3)

                    val result =
                        agent.walk(
                            SubtreeWalker.Request(Oid.parse(IF_DESCR), RequestPriority.INTERACTIVE),
                        )

                    result.leaves.map { it.oid.toDottedString() } shouldContainExactly
                        listOf("$IF_DESCR.1", "$IF_DESCR.2", "$IF_DESCR.3")
                    result.end shouldBe OidTraverser.End.EXHAUSTED
                }

                it("stops at the leaf limit") {
                    val agent = FakeAgent().withInterfaceTable(rows = 40)

                    val result =
                        agent.walk(
                            SubtreeWalker.Request(
                                Oid.parse(IF_DESCR),
                                RequestPriority.INTERACTIVE,
                                leafLimit = 25,
                            ),
                        )

                    result.leaves shouldHaveSize 25
                    result.end shouldBe OidTraverser.End.LIMIT_REACHED
                }

                it("walks with GETNEXT before discovery proves GETBULK") {
                    val agent = FakeAgent().withSystemGroup()
                    val client = agent.client(profile = agent.startingProfile())

                    val result =
                        SubtreeWalker(client)
                            .walk(
                                SubtreeWalker.Request(
                                    Oid.parse(SYSTEM),
                                    RequestPriority.INTERACTIVE,
                                ),
                            )
                            .get(10, TimeUnit.SECONDS)

                    result.leaves shouldHaveSize 4
                    agent.requests.map { it.type }.toSet() shouldBe setOf(PDU.GETNEXT)
                }

                it("walks SNMPv1 agents with GETNEXT") {
                    val agent = FakeAgent(SnmpConstants.version1).withSystemGroup()

                    val result =
                        agent.walk(
                            SubtreeWalker.Request(Oid.parse(SYSTEM), RequestPriority.INTERACTIVE),
                        )

                    result.leaves shouldHaveSize 4
                    agent.requests.map { it.type }.toSet() shouldBe setOf(PDU.GETNEXT)
                }

                it("reports an unreachable agent") {
                    val agent = FakeAgent().withSystemGroup()
                    agent.isReachable = false

                    val result =
                        agent.walk(
                            SubtreeWalker.Request(Oid.parse(SYSTEM), RequestPriority.INTERACTIVE),
                        )

                    result.end shouldBe OidTraverser.End.NO_RESPONSE
                }

                it("falls back to GETNEXT when an agent leaves large GETBULK requests unanswered") {
                    val agent = FakeAgent().withInterfaceTable(rows = 40)
                    agent.maxBulkRepetitionsAnswered = 5
                    val client = agent.client()

                    val result =
                        SubtreeWalker(client).walk(ifDescrRequest()).get(10, TimeUnit.SECONDS)

                    result.leaves shouldHaveSize 40
                    result.end shouldBe OidTraverser.End.EXHAUSTED
                    client.profile.supportsGetBulk shouldBe false
                    client.scheduler.connection.state.isWaitingToReconnect shouldBe false
                }

                it("keeps its limits when an unreachable agent leaves a walk unanswered") {
                    val agent = FakeAgent().withInterfaceTable(rows = 40)
                    agent.isReachable = false
                    val client = agent.client()

                    val result =
                        SubtreeWalker(client).walk(ifDescrRequest()).get(10, TimeUnit.SECONDS)

                    result.end shouldBe OidTraverser.End.NO_RESPONSE
                    agent.requests shouldHaveSize 2
                    client.profile.maxBulkRepetitions shouldBe SnmpAgentProfile.MAX_BULK_REPETITIONS
                    client.profile.supportsGetBulk shouldBe true
                }

                it("keeps its limits when walks are refused while waiting to reconnect") {
                    val agent = FakeAgent().withInterfaceTable(rows = 40)
                    val client = agent.client()
                    agent.isReachable = false
                    repeat(SnmpAgentProfile.UNANSWERED_REQUESTS_BEFORE_RECONNECT) {
                        SnmpReader(client)
                            .get(listOf(Oid.parse("$IF_DESCR.1")))
                            .get(10, TimeUnit.SECONDS)
                    }
                    val sentBefore = agent.requests.size

                    val result =
                        SubtreeWalker(client).walk(ifDescrRequest()).get(10, TimeUnit.SECONDS)

                    result.end shouldBe OidTraverser.End.NO_RESPONSE
                    agent.requests.size shouldBe sentBefore
                    client.profile.maxBulkRepetitions shouldBe SnmpAgentProfile.MAX_BULK_REPETITIONS
                    client.profile.supportsGetBulk shouldBe true
                }

                FakeAgentResponder.GetBulkRefusal.entries.forEach { refusal ->
                    it("walks with GETNEXT when the agent refuses GETBULK as $refusal") {
                        val agent = FakeAgent().withInterfaceTable(rows = 40)
                        agent.getBulkRefusal = refusal
                        val client = agent.client()

                        val first =
                            SubtreeWalker(client).walk(ifDescrRequest()).get(10, TimeUnit.SECONDS)
                        val sentBefore = agent.requests.size
                        val second =
                            SubtreeWalker(client).walk(ifDescrRequest()).get(10, TimeUnit.SECONDS)

                        first.leaves shouldHaveSize 40
                        second.leaves shouldHaveSize 40
                        client.profile.supportsGetBulk shouldBe false
                        agent.requests.drop(sentBefore).map { it.type } shouldNotContain PDU.GETBULK
                        client.scheduler.connection.state.isWaitingToReconnect shouldBe false
                    }
                }
            }
        },
    )
