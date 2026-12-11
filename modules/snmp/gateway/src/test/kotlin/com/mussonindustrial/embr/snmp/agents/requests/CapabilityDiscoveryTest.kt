package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.testing.FakeAgent
import com.mussonindustrial.embr.snmp.testing.FakeAgentResponder
import com.mussonindustrial.embr.snmp.testing.client
import com.mussonindustrial.embr.snmp.testing.startingProfile
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import java.time.Duration
import java.util.concurrent.TimeUnit
import org.snmp4j.mp.SnmpConstants
import org.snmp4j.smi.OID

class CapabilityDiscoveryTest :
    DescribeSpec(
        {
            fun agentWithSysObjectId() =
                FakeAgent().apply { mib[SnmpConstants.sysObjectID] = OID("1.3.6.1.4.1.248") }

            fun FakeAgent.discoveredClient() =
                client(profile = startingProfile()).also {
                    it.capabilities.discover().get(60, TimeUnit.SECONDS)
                }

            describe("CapabilityDiscovery") {
                it("leaves an unrestricted agent's limits open") {
                    val client = agentWithSysObjectId().discoveredClient()

                    client.capabilities.isComplete shouldBe true
                    client.profile.maxBindingsPerRequest shouldBe
                        SnmpAgentProfile.UNLIMITED_BINDINGS
                    client.profile.supportsGetBulk shouldBe true
                    client.profile.maxBulkRepetitions shouldBe SnmpAgentProfile.MAX_BULK_REPETITIONS
                }

                it("grows the limits of an unrestricted agent past the starting size") {
                    val client = agentWithSysObjectId().discoveredClient()

                    client.profile.maxRequestPduSize shouldBeGreaterThan 30000
                    client.profile.maxResponsePduSize shouldBeGreaterThan 30000
                }

                it("leaves an agent that rejects large requests at the size it accepts") {
                    val agent = agentWithSysObjectId()
                    agent.maxResponseSize = 600
                    agent.answersOversizedWithTooBig = false
                    agent.timeout = Duration.ofMillis(200)
                    val started = System.nanoTime()

                    val client = agent.discoveredClient()

                    client.profile.maxResponsePduSize shouldBeLessThanOrEqual 600
                    Duration.ofNanos(System.nanoTime() - started) shouldBeLessThan
                        Duration.ofSeconds(3)
                }

                it("finds the largest response the agent will send") {
                    val agent = agentWithSysObjectId()
                    agent.maxResponseSize = 1024

                    val client = agent.discoveredClient()

                    client.profile.maxResponsePduSize shouldBeLessThanOrEqual 1024
                    client.profile.maxResponsePduSize shouldBeGreaterThan 900
                }

                it("finds the largest response of an agent that drops oversized requests") {
                    val agent = agentWithSysObjectId()
                    agent.maxResponseSize = 1024
                    agent.answersOversizedWithTooBig = false

                    val client = agent.discoveredClient()

                    client.profile.maxResponsePduSize shouldBeGreaterThan 900
                    client.scheduler.connection.state.isWaitingToReconnect shouldBe false
                }

                it("leaves the profile unchanged and retries later when the agent is unreachable") {
                    val agent = agentWithSysObjectId()
                    agent.isReachable = false

                    val client = agent.discoveredClient()

                    client.capabilities.isComplete shouldBe false
                    client.profile.maxResponsePduSize shouldBe SnmpAgentProfile.STARTING_PDU_SIZE
                    client.profile.supportsGetBulk shouldBe false
                }

                it("finds that an agent answers one OID per request") {
                    val agent = agentWithSysObjectId()
                    agent.maxBindingsAnswered = 1

                    agent.discoveredClient().profile.maxBindingsPerRequest shouldBe 1
                }

                FakeAgentResponder.GetBulkRefusal.entries.forEach { refusal ->
                    it("finds that an agent refusing GETBULK as $refusal does not support it") {
                        val agent = agentWithSysObjectId()
                        agent.getBulkRefusal = refusal

                        agent.discoveredClient().profile.supportsGetBulk shouldBe false
                    }
                }

                it("finds the most GETBULK repetitions an agent answers") {
                    val agent = agentWithSysObjectId()
                    agent.maxBulkRepetitionsAnswered = 5

                    val client = agent.discoveredClient()

                    client.profile.supportsGetBulk shouldBe true
                    client.profile.maxBulkRepetitions shouldBe 5
                }
            }
        },
    )
