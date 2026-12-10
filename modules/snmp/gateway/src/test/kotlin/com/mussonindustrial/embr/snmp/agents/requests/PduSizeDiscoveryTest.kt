package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.testing.FakeAgent
import com.mussonindustrial.embr.snmp.testing.client
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import java.util.concurrent.TimeUnit
import org.snmp4j.mp.SnmpConstants
import org.snmp4j.smi.OID

class PduSizeDiscoveryTest :
    DescribeSpec(
        {
            fun agentWithSysObjectId() =
                FakeAgent().apply { mib[SnmpConstants.sysObjectID] = OID("1.3.6.1.4.1.248") }

            describe("PduSizeDiscovery") {
                it("finds the largest response the agent will send") {
                    val agent = agentWithSysObjectId()
                    agent.maxResponseSize = 1024
                    val client = agent.client()
                    val discovery = PduSizeDiscovery(client)

                    discovery.discoverIfNeeded().get(30, TimeUnit.SECONDS)

                    discovery.isComplete shouldBe true
                    client.profile.maxResponsePduSize shouldBeLessThanOrEqual 1024
                    client.profile.maxResponsePduSize shouldBeGreaterThan 900
                }

                it("leaves the profile unchanged and retries later when the agent is unreachable") {
                    val agent = agentWithSysObjectId()
                    agent.isReachable = false
                    val client = agent.client()
                    val discovery = PduSizeDiscovery(client)

                    discovery.discoverIfNeeded().get(30, TimeUnit.SECONDS)

                    discovery.isComplete shouldBe false
                    client.profile.maxResponsePduSize shouldBe SnmpAgentProfile.DEFAULT_MAX_PDU_SIZE
                }

                it("finds the largest response of an agent that drops oversized requests") {
                    val agent = agentWithSysObjectId()
                    agent.maxResponseSize = 1024
                    agent.answersOversizedWithTooBig = false
                    val client = agent.client()
                    val discovery = PduSizeDiscovery(client)

                    discovery.discoverIfNeeded().get(60, TimeUnit.SECONDS)

                    discovery.isComplete shouldBe true
                    client.profile.maxResponsePduSize shouldBeGreaterThan 900
                    client.scheduler.connection.state.isWaitingToReconnect shouldBe false
                }
            }
        },
    )
