package com.mussonindustrial.embr.snmp.agents.capabilities

import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.AgentReconnected
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.AgentStarted
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.GetBulkFailedWhereGetNextAnswered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ResponseTooBig
import com.mussonindustrial.embr.snmp.testing.FakeAgent
import com.mussonindustrial.embr.snmp.testing.MutableClock
import com.mussonindustrial.embr.snmp.testing.client
import com.mussonindustrial.embr.snmp.testing.startingProfile
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.time.Instant
import java.util.concurrent.TimeUnit
import org.snmp4j.mp.SnmpConstants
import org.snmp4j.smi.OID

class SnmpAgentRediscoveryTest :
    DescribeSpec(
        {
            fun agent() =
                FakeAgent().apply { mib[SnmpConstants.sysObjectID] = OID("1.3.6.1.4.1.248") }

            fun eventually(condition: () -> Boolean): Boolean {
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
                while (!condition() && System.nanoTime() < deadline) Thread.sleep(10)
                return condition()
            }

            describe("Capability rediscovery") {
                it("discovers capabilities when the agent starts") {
                    val agent = agent()
                    val client = agent.client(profile = agent.startingProfile())

                    client.publish(AgentStarted)

                    eventually { client.profile.supportsGetBulk } shouldBe true
                }

                it("discovers capabilities again when the agent reconnects") {
                    val agent = agent()
                    val client = agent.client(profile = agent.startingProfile())

                    client.publish(AgentReconnected)

                    eventually { client.profile.supportsGetBulk } shouldBe true
                }

                it("rediscovers after lowering a limit for a response that was too big") {
                    val client = agent().client()

                    client.publish(ResponseTooBig(1000, bindings = 20))

                    eventually { client.profile.maxResponsePduSize > 999 } shouldBe true
                }

                it("waits before rediscovering after a repeated lowered limit") {
                    val client = agent().client()
                    client.publish(GetBulkFailedWhereGetNextAnswered)
                    eventually { client.profile.supportsGetBulk } shouldBe true

                    client.publish(GetBulkFailedWhereGetNextAnswered)
                    Thread.sleep(500)

                    client.profile.supportsGetBulk shouldBe false
                }

                it("rediscovers right away again after a quiet period") {
                    val clock = MutableClock(Instant.now())
                    val client = agent().client(clock = clock)
                    client.publish(GetBulkFailedWhereGetNextAnswered)
                    eventually { client.profile.supportsGetBulk } shouldBe true

                    clock.advance(SnmpAgentRediscovery.BACKOFF.maximum.plusSeconds(1))
                    client.publish(GetBulkFailedWhereGetNextAnswered)

                    eventually { client.profile.supportsGetBulk } shouldBe true
                }

                it("explains the latest adaptation") {
                    val client = agent().apply { isReachable = false }.client()

                    client.publish(GetBulkFailedWhereGetNextAnswered)

                    client.adaptations.latest?.description.orEmpty() shouldContain
                        "GETBULK support: true → false"
                }
            }
        },
    )
