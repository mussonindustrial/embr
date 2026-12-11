package com.mussonindustrial.embr.snmp.agents.opc.browse

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.time.Duration
import java.time.Instant

class PollCycleTest :
    DescribeSpec(
        {
            val start = Instant.parse("2026-01-01T00:00:00Z")
            val interval = Duration.ofSeconds(1)

            describe("PollCycle") {
                it("gives a poll a deadline one interval after it starts") {
                    OidPolling.PollCycle(interval).start(start) shouldBe start.plus(interval)
                }

                it("skips a poll while the previous one is still running") {
                    val cycle = OidPolling.PollCycle(interval)
                    cycle.start(start)

                    cycle.start(start.plus(interval)) shouldBe null
                }

                it("reports a poll that finished by its deadline as on time") {
                    val cycle = OidPolling.PollCycle(interval)
                    cycle.start(start)

                    cycle.finish(start.plus(interval)) shouldBe true
                }

                it("reports a poll that finished after its deadline as late") {
                    val cycle = OidPolling.PollCycle(interval)
                    cycle.start(start)

                    cycle.finish(start.plus(interval).plusMillis(1)) shouldBe false
                }

                it("starts the next poll once the previous one finished") {
                    val cycle = OidPolling.PollCycle(interval)
                    cycle.start(start)
                    cycle.finish(start.plusMillis(100))

                    cycle.start(start.plus(interval)) shouldBe start.plus(interval).plus(interval)
                }
            }
        },
    )
