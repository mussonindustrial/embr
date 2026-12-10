package com.mussonindustrial.embr.snmp.agents.scheduling

import com.mussonindustrial.embr.snmp.agents.scheduling.CircuitBreaker.Admission
import com.mussonindustrial.embr.snmp.testing.MutableClock
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class CircuitBreakerTest :
    DescribeSpec(
        {
            fun breakerAfterFailures(clock: MutableClock, failures: Int) =
                CircuitBreaker(clock).apply {
                    repeat(failures) { recordNoResponse(Admission.Admitted) }
                }

            describe("CircuitBreaker") {
                it("stays closed below the failure threshold") {
                    val breaker =
                        breakerAfterFailures(MutableClock(), CircuitBreaker.FAILURE_THRESHOLD - 1)

                    breaker.isOpen shouldBe false
                    breaker.admit(mayProbe = false) shouldBe Admission.Admitted
                }

                it("opens at the failure threshold and rejects requests") {
                    val breaker =
                        breakerAfterFailures(MutableClock(), CircuitBreaker.FAILURE_THRESHOLD)

                    breaker.isOpen shouldBe true
                    breaker.admit(mayProbe = true) shouldBe Admission.Rejected
                }

                it("admits a single probe once the backoff has elapsed") {
                    val clock = MutableClock()
                    val breaker = breakerAfterFailures(clock, CircuitBreaker.FAILURE_THRESHOLD)

                    clock.advance(CircuitBreaker.INITIAL_BACKOFF)

                    breaker.admit(mayProbe = true) shouldBe Admission.Probe
                    breaker.admit(mayProbe = true) shouldBe Admission.Rejected
                }

                it("never lets a request that may not probe hold the probe") {
                    val clock = MutableClock()
                    val breaker = breakerAfterFailures(clock, CircuitBreaker.FAILURE_THRESHOLD)
                    clock.advance(CircuitBreaker.INITIAL_BACKOFF)

                    breaker.admit(mayProbe = false) shouldBe Admission.Rejected
                    breaker.admit(mayProbe = true) shouldBe Admission.Probe
                }

                it("closes when the probe is answered") {
                    val clock = MutableClock()
                    val breaker = breakerAfterFailures(clock, CircuitBreaker.FAILURE_THRESHOLD)
                    clock.advance(CircuitBreaker.INITIAL_BACKOFF)
                    breaker.admit(mayProbe = true)

                    breaker.recordResponse()

                    breaker.isOpen shouldBe false
                    breaker.admit(mayProbe = false) shouldBe Admission.Admitted
                }

                it("doubles the backoff when the probe goes unanswered") {
                    val clock = MutableClock()
                    val breaker = breakerAfterFailures(clock, CircuitBreaker.FAILURE_THRESHOLD)
                    clock.advance(CircuitBreaker.INITIAL_BACKOFF)
                    val probe = breaker.admit(mayProbe = true)

                    breaker.recordNoResponse(probe)
                    clock.advance(CircuitBreaker.INITIAL_BACKOFF)

                    breaker.admit(mayProbe = true) shouldBe Admission.Rejected
                    clock.advance(CircuitBreaker.INITIAL_BACKOFF)
                    breaker.admit(mayProbe = true) shouldBe Admission.Probe
                }
            }
        },
    )
