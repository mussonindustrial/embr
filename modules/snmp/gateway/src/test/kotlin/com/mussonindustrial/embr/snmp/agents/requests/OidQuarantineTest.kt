package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.testing.MutableClock
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.time.Duration

class OidQuarantineTest :
    DescribeSpec(
        {
            val oid = Oid.parse("1.3.6.1.4.1.99.1.0")
            val backoff = SnmpAgentProfile.QUARANTINE_BACKOFF

            describe("OidQuarantine") {
                it("holds a result until the wait has passed") {
                    val clock = MutableClock()
                    val quarantine = OidQuarantine(clock)

                    quarantine.hold(oid, SnmpResult.NoResponse, backoff) shouldBe true
                    val heldResult = quarantine.heldResult(oid)
                    clock.advance(SnmpAgentProfile.QUARANTINE_BACKOFF.initial)

                    heldResult shouldBe SnmpResult.NoResponse
                    quarantine.heldResult(oid) shouldBe null
                    quarantine.isQuarantined(oid) shouldBe true
                }

                it("doubles the wait after each failed retry up to the maximum") {
                    val clock = MutableClock()
                    val quarantine = OidQuarantine(clock)
                    var wait = SnmpAgentProfile.QUARANTINE_BACKOFF.initial
                    quarantine.hold(oid, SnmpResult.NoResponse, backoff)

                    repeat(10) {
                        clock.advance(wait)
                        quarantine.hold(oid, SnmpResult.NoResponse, backoff)
                        wait =
                            minOf(wait.multipliedBy(2), SnmpAgentProfile.QUARANTINE_BACKOFF.maximum)
                    }
                    clock.advance(
                        SnmpAgentProfile.QUARANTINE_BACKOFF.maximum.minus(Duration.ofSeconds(1)),
                    )

                    quarantine.heldResult(oid) shouldBe SnmpResult.NoResponse
                    clock.advance(Duration.ofSeconds(1))
                    quarantine.heldResult(oid) shouldBe null
                }

                it("does not extend the wait before a retry is due") {
                    val clock = MutableClock()
                    val quarantine = OidQuarantine(clock)
                    quarantine.hold(oid, SnmpResult.NoResponse, backoff)

                    quarantine.hold(oid, SnmpResult.NoResponse, backoff) shouldBe false
                    clock.advance(SnmpAgentProfile.QUARANTINE_BACKOFF.initial)

                    quarantine.heldResult(oid) shouldBe null
                }

                it("forgets a released OID") {
                    val quarantine = OidQuarantine(MutableClock())
                    quarantine.hold(oid, SnmpResult.NoResponse, backoff)

                    quarantine.release(oid)

                    quarantine.isQuarantined(oid) shouldBe false
                    quarantine.size shouldBe 0
                }
            }
        },
    )
