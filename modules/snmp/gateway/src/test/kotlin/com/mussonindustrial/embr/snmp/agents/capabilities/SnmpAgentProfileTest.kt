package com.mussonindustrial.embr.snmp.agents.capabilities

import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.CapabilitiesDiscovered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.CapabilityLowered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.GetBulkFailedWhereGetNextAnswered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.LossAboveSize
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.OnlySingleOidsAnswered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ResponseTooBig
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentStateKey
import com.mussonindustrial.embr.snmp.testing.handle
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

class SnmpAgentProfileTest :
    DescribeSpec(
        {
            val open = SnmpAgentProfile.Capabilities(1400, 1400, 50, true, 25)

            describe("SnmpAgentProfile") {
                it("starts small, with GETNEXT only") {
                    val profile = SnmpAgentProfile()

                    profile.maxRequestPduSize shouldBe SnmpAgentProfile.STARTING_PDU_SIZE
                    profile.supportsGetBulk shouldBe false
                }

                it("uses discovered capabilities and reports each one that changed") {
                    val profile = SnmpAgentProfile()
                    val capabilities = SnmpAgentProfile.Capabilities(4000, 3000, 12, true, 10)

                    val handled = profile.handle(CapabilitiesDiscovered(capabilities))

                    profile.maxRequestPduSize shouldBe 4000
                    profile.maxResponsePduSize shouldBe 3000
                    profile.maxBindingsPerRequest shouldBe 12
                    profile.supportsGetBulk shouldBe true
                    profile.maxBulkRepetitions shouldBe 10
                    handled.changes.map { it.key } shouldContainExactly
                        listOf(
                            SnmpAgentStateKey.MAX_REQUEST_SIZE,
                            SnmpAgentStateKey.MAX_RESPONSE_SIZE,
                            SnmpAgentStateKey.MAX_BINDINGS,
                            SnmpAgentStateKey.GETBULK,
                            SnmpAgentStateKey.MAX_REPETITIONS,
                        )
                    handled.published.shouldBeEmpty()
                }

                it("reports nothing when discovery confirms what it already uses") {
                    val handled = SnmpAgentProfile(open).handle(CapabilitiesDiscovered(open))

                    handled.changes.shouldBeEmpty()
                }

                it("limits the response size below a response that was too big") {
                    val profile = SnmpAgentProfile(open)

                    val handled = profile.handle(ResponseTooBig(1000, bindings = 20))

                    profile.maxResponsePduSize shouldBe 999
                    profile.maxBindingsPerRequest shouldBe 50
                    handled.published.single().shouldBeInstanceOf<CapabilityLowered>()
                }

                it("halves the OIDs per request when even a small response was too big") {
                    val profile = SnmpAgentProfile(open)

                    profile.handle(ResponseTooBig(SnmpAgentProfile.MINIMUM_PDU_SIZE, 8))

                    profile.maxBindingsPerRequest shouldBe 4
                    profile.maxResponsePduSize shouldBe SnmpAgentProfile.MINIMUM_PDU_SIZE
                }

                it("never raises a limit when a response was too big") {
                    val profile = SnmpAgentProfile(open)
                    profile.handle(ResponseTooBig(1000, bindings = 20))

                    val handled = profile.handle(ResponseTooBig(1400, bindings = 20))

                    profile.maxResponsePduSize shouldBe 999
                    handled.changes.shouldBeEmpty()
                    handled.published.shouldBeEmpty()
                }

                it("limits the response size to what arrived when larger replies were lost") {
                    val profile = SnmpAgentProfile(open)

                    val handled = profile.handle(LossAboveSize(900))

                    profile.maxResponsePduSize shouldBe 900
                    handled.published.single().shouldBeInstanceOf<CapabilityLowered>()
                }

                it("sends one OID per request when only single OIDs were answered") {
                    val profile = SnmpAgentProfile(open)

                    profile.handle(OnlySingleOidsAnswered)

                    profile.maxBindingsPerRequest shouldBe 1
                }

                it("walks with GETNEXT when GETBULK failed where GETNEXT was answered") {
                    val profile = SnmpAgentProfile(open)

                    val handled = profile.handle(GetBulkFailedWhereGetNextAnswered)

                    profile.supportsGetBulk shouldBe false
                    handled.changes.single().description shouldBe
                        "GETBULK support: true → false because GETBULK failed where GETNEXT answered"
                    handled.published.single().shouldBeInstanceOf<CapabilityLowered>()
                }
            }
        },
    )
