package com.mussonindustrial.embr.snmp.agents.reading

import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.OidAnsweredAlone
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.OidFailedAlone
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.OidMissingAlone
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentStateKey
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.testing.MutableClock
import com.mussonindustrial.embr.snmp.testing.handle
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import java.time.Duration

class OidQuarantineTest :
    DescribeSpec(
        {
            val oid = Oid.parse("1.3.6.1.4.1.99.1.0")
            val failed = OidFailedAlone(oid, SnmpResult.NoResponse)
            val backoff = OidQuarantine.FAILED_OID_BACKOFF

            describe("OidQuarantine") {
                it("holds a failed OID's result until the wait has passed") {
                    val clock = MutableClock()
                    val quarantine = OidQuarantine(clock)

                    val handled = quarantine.handle(failed)
                    val heldResult = quarantine.heldResult(oid)
                    clock.advance(backoff.initial)

                    heldResult shouldBe SnmpResult.NoResponse
                    quarantine.heldResult(oid) shouldBe null
                    quarantine.isQuarantined(oid) shouldBe true
                    handled.changes.single().key shouldBe SnmpAgentStateKey.QUARANTINE
                }

                it("holds back an OID the agent does not have") {
                    val quarantine = OidQuarantine(MutableClock())

                    quarantine.handle(OidMissingAlone(oid))

                    quarantine.heldResult(oid) shouldBe SnmpResult.NotFound
                }

                it("doubles the wait after each failed retry up to the maximum") {
                    val clock = MutableClock()
                    val quarantine = OidQuarantine(clock)
                    var wait = backoff.initial
                    quarantine.handle(failed)

                    repeat(10) {
                        clock.advance(wait)
                        quarantine.handle(failed)
                        wait = minOf(wait.multipliedBy(2), backoff.maximum)
                    }
                    clock.advance(backoff.maximum.minus(Duration.ofSeconds(1)))

                    quarantine.heldResult(oid) shouldBe SnmpResult.NoResponse
                    clock.advance(Duration.ofSeconds(1))
                    quarantine.heldResult(oid) shouldBe null
                }

                it("does not extend the wait or report again before a retry is due") {
                    val clock = MutableClock()
                    val quarantine = OidQuarantine(clock)
                    quarantine.handle(failed)

                    val handled = quarantine.handle(failed)
                    clock.advance(backoff.initial)

                    quarantine.heldResult(oid) shouldBe null
                    handled.changes.shouldBeEmpty()
                }

                it("releases an OID that answered alone") {
                    val quarantine = OidQuarantine(MutableClock())
                    quarantine.handle(failed)

                    val handled = quarantine.handle(OidAnsweredAlone(oid))

                    quarantine.isQuarantined(oid) shouldBe false
                    quarantine.size shouldBe 0
                    handled.changes.single().to shouldBe "answering"
                }
            }
        },
    )
