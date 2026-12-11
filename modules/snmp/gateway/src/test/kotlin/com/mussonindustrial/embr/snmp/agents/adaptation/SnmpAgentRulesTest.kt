package com.mussonindustrial.embr.snmp.agents.adaptation

import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.CapabilitiesDiscovered
import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.GetBulkFailedWhereGetNextAnswered
import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.OidFailedAlone
import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.OnlySingleOidsAnswered
import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.QuarantinedOidAnswered
import com.mussonindustrial.embr.snmp.agents.adaptation.SnmpAgentObservation.ResponseTooBig
import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.requests.SnmpResult
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.testing.FakeAgent
import com.mussonindustrial.embr.snmp.testing.FakeAgentResponder
import com.mussonindustrial.embr.snmp.testing.MutableClock
import com.mussonindustrial.embr.snmp.testing.OPEN_PDU_SIZE
import com.mussonindustrial.embr.snmp.testing.client
import com.mussonindustrial.embr.snmp.testing.startingProfile
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.time.Instant
import java.util.concurrent.TimeUnit
import org.snmp4j.mp.SnmpConstants
import org.snmp4j.smi.OID

class SnmpAgentRulesTest :
    DescribeSpec(
        {
            val oid = Oid.parse("1.3.6.1.4.1.99.1.0")

            fun agent() =
                FakeAgent().apply { mib[SnmpConstants.sysObjectID] = OID("1.3.6.1.4.1.248") }

            fun unreachableAgent() = agent().apply { isReachable = false }

            fun eventually(condition: () -> Boolean): Boolean {
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
                while (!condition() && System.nanoTime() < deadline) Thread.sleep(10)
                return condition()
            }

            describe("SNMP agent rules") {
                it("discover capabilities when the agent starts") {
                    val agent = agent()
                    val client = agent.client(profile = agent.startingProfile())

                    client.adaptation.observe(SnmpAgentObservation.AgentStarted)

                    eventually { client.profile.supportsGetBulk } shouldBe true
                }

                it("discover capabilities again when the agent reconnects") {
                    val agent = agent()
                    val client = agent.client(profile = agent.startingProfile())

                    client.adaptation.observe(SnmpAgentObservation.AgentReconnected)

                    eventually { client.profile.supportsGetBulk } shouldBe true
                }

                it("use discovered capabilities") {
                    val agent = agent()
                    val client = agent.client(profile = agent.startingProfile())
                    val capabilities = SnmpAgentProfile.Capabilities(4000, 3000, 12, true, 10)

                    client.adaptation.observe(CapabilitiesDiscovered(capabilities))

                    client.profile.maxRequestPduSize shouldBe 4000
                    client.profile.maxResponsePduSize shouldBe 3000
                    client.profile.maxBindingsPerRequest shouldBe 12
                    client.profile.supportsGetBulk shouldBe true
                    client.profile.maxBulkRepetitions shouldBe 10
                }

                it("limit the response size below a response that was too big") {
                    val client = unreachableAgent().client()

                    client.adaptation.observe(ResponseTooBig(1000, bindings = 20))

                    client.profile.maxResponsePduSize shouldBe 999
                    client.profile.maxBindingsPerRequest shouldBe
                        SnmpAgentProfile.UNLIMITED_BINDINGS
                }

                it("halve the OIDs per request when even a small response was too big") {
                    val client = unreachableAgent().client()

                    client.adaptation.observe(
                        ResponseTooBig(SnmpAgentProfile.MINIMUM_PDU_SIZE, bindings = 8),
                    )

                    client.profile.maxBindingsPerRequest shouldBe 4
                    client.profile.maxResponsePduSize shouldBe SnmpAgentProfile.MINIMUM_PDU_SIZE
                }

                it("never raise a limit when a response was too big") {
                    val client = unreachableAgent().client()
                    client.adaptation.observe(ResponseTooBig(1000, bindings = 20))

                    client.adaptation.observe(ResponseTooBig(OPEN_PDU_SIZE, bindings = 20))

                    client.profile.maxResponsePduSize shouldBe 999
                }

                it("rediscover after lowering a limit for a response that was too big") {
                    val client = agent().client()

                    client.adaptation.observe(ResponseTooBig(1000, bindings = 20))

                    eventually { client.profile.maxResponsePduSize > 999 } shouldBe true
                }

                it("send one OID per request when only single OIDs were answered") {
                    val agent = agent()
                    agent.maxBindingsAnswered = 1
                    val client = agent.client()

                    client.adaptation.observe(OnlySingleOidsAnswered)

                    client.profile.maxBindingsPerRequest shouldBe 1
                }

                it("walk with GETNEXT when GETBULK failed where GETNEXT was answered") {
                    val agent = agent()
                    agent.getBulkRefusal = FakeAgentResponder.GetBulkRefusal.IGNORED
                    val client = agent.client()

                    client.adaptation.observe(GetBulkFailedWhereGetNextAnswered)

                    client.profile.supportsGetBulk shouldBe false
                }

                it("rediscover right away after the first lowered limit") {
                    val client = agent().client()

                    client.adaptation.observe(GetBulkFailedWhereGetNextAnswered)

                    eventually { client.profile.supportsGetBulk } shouldBe true
                }

                it("wait before rediscovering after a repeated lowered limit") {
                    val client = agent().client()
                    client.adaptation.observe(GetBulkFailedWhereGetNextAnswered)
                    eventually { client.profile.supportsGetBulk } shouldBe true

                    client.adaptation.observe(GetBulkFailedWhereGetNextAnswered)
                    Thread.sleep(500)

                    client.profile.supportsGetBulk shouldBe false
                }

                it("rediscover right away again after a quiet period") {
                    val clock = MutableClock(Instant.now())
                    val client = agent().client(clock = clock)
                    client.adaptation.observe(GetBulkFailedWhereGetNextAnswered)
                    eventually { client.profile.supportsGetBulk } shouldBe true

                    clock.advance(SnmpAgentProfile.REDISCOVERY_BACKOFF.maximum.plusSeconds(1))
                    client.adaptation.observe(GetBulkFailedWhereGetNextAnswered)

                    eventually { client.profile.supportsGetBulk } shouldBe true
                }

                it("quarantine an OID that failed alone") {
                    val client = agent().client()

                    client.adaptation.observe(OidFailedAlone(oid, SnmpResult.NoResponse))

                    client.quarantine.heldResult(oid) shouldBe SnmpResult.NoResponse
                }

                it("hold back an OID the agent does not have") {
                    val client = agent().client()

                    client.adaptation.observe(SnmpAgentObservation.OidMissingAlone(oid))

                    client.quarantine.heldResult(oid) shouldBe SnmpResult.NotFound
                }

                it("release a quarantined OID that answered") {
                    val client = agent().client()
                    client.adaptation.observe(OidFailedAlone(oid, SnmpResult.NoResponse))

                    client.adaptation.observe(QuarantinedOidAnswered(oid))

                    client.quarantine.isQuarantined(oid) shouldBe false
                }
            }
        },
    )
