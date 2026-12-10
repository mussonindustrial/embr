package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.testing.FakeAgent
import com.mussonindustrial.embr.snmp.testing.IF_DESCR
import com.mussonindustrial.embr.snmp.testing.SYSTEM
import com.mussonindustrial.embr.snmp.testing.channel
import com.mussonindustrial.embr.snmp.testing.withInterfaceTable
import com.mussonindustrial.embr.snmp.testing.withSystemGroup
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import java.util.concurrent.TimeUnit
import org.snmp4j.PDU
import org.snmp4j.mp.SnmpConstants
import org.snmp4j.smi.OID

class SubtreeWalkerTest :
    DescribeSpec(
        {
            fun FakeAgent.walk(request: WalkRequest): WalkResult =
                SubtreeWalker(channel()).walk(request).get(10, TimeUnit.SECONDS)

            describe("SubtreeWalker") {
                it("returns every leaf of the subtree and nothing beyond it") {
                    val agent = FakeAgent().withSystemGroup().withInterfaceTable(rows = 3)

                    val result = agent.walk(WalkRequest(OID(IF_DESCR), RequestPriority.Interactive))

                    result.leaves.map { it.oid.toDottedString() } shouldContainExactly
                        listOf("$IF_DESCR.1", "$IF_DESCR.2", "$IF_DESCR.3")
                    result.end shouldBe WalkEnd.SubtreeExhausted
                }

                it("stops at the leaf limit") {
                    val agent = FakeAgent().withInterfaceTable(rows = 40)

                    val result =
                        agent.walk(
                            WalkRequest(OID(IF_DESCR), RequestPriority.Interactive, leafLimit = 25),
                        )

                    result.leaves shouldHaveSize 25
                    result.end shouldBe WalkEnd.LeafLimitReached
                }

                it("walks SNMPv1 agents with GETNEXT") {
                    val agent = FakeAgent(SnmpConstants.version1).withSystemGroup()

                    val result = agent.walk(WalkRequest(OID(SYSTEM), RequestPriority.Interactive))

                    result.leaves shouldHaveSize 4
                    agent.requests.map { it.type }.toSet() shouldBe setOf(PDU.GETNEXT)
                }

                it("reports an unreachable agent") {
                    val agent = FakeAgent().withSystemGroup()
                    agent.isReachable = false

                    val result = agent.walk(WalkRequest(OID(SYSTEM), RequestPriority.Interactive))

                    result.end shouldBe WalkEnd.NoResponse
                }

                it("asks for fewer repetitions when an agent leaves large requests unanswered") {
                    val agent = FakeAgent().withInterfaceTable(rows = 40)
                    agent.maxBulkRepetitionsAnswered = 5
                    val channel = agent.channel()

                    val result =
                        SubtreeWalker(channel)
                            .walk(WalkRequest(OID(IF_DESCR), RequestPriority.Interactive))
                            .get(10, TimeUnit.SECONDS)

                    result.leaves shouldHaveSize 40
                    result.end shouldBe WalkEnd.SubtreeExhausted
                    channel.profile.maxBulkRepetitions shouldBeLessThanOrEqual 5
                    channel.scheduler.breaker.isOpen shouldBe false
                }
            }
        },
    )
