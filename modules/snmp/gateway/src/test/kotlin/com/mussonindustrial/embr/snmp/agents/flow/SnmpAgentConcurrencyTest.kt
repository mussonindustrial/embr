package com.mussonindustrial.embr.snmp.agents.flow

import com.mussonindustrial.embr.snmp.agents.scheduling.RequestOutcome
import com.mussonindustrial.embr.snmp.testing.MutableClock
import com.mussonindustrial.embr.snmp.testing.handle
import com.mussonindustrial.embr.snmp.testing.requestCompleted
import com.mussonindustrial.embr.snmp.testing.responseWith
import com.mussonindustrial.embr.snmp.util.Backoff
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.time.Duration

class SnmpAgentConcurrencyTest :
    DescribeSpec(
        {
            val probeBackoff = Backoff(Duration.ofMinutes(1), Duration.ofMinutes(30))

            val dropped =
                requestCompleted(
                    RequestOutcome.Unanswered(agentAnsweredMeanwhile = true),
                    overlapped = true,
                )

            fun limit(clock: MutableClock = MutableClock(), initial: Int = 1) =
                SnmpAgentConcurrency(clock, initial, maximum = 8, probeBackoff)

            fun SnmpAgentConcurrency.answer(
                millis: Long,
                count: Int = 1,
                ranAlone: Boolean = false,
                othersWaiting: Boolean = true,
                bindings: Int = 4,
            ) =
                repeat(count) {
                    handle(
                        requestCompleted(
                            RequestOutcome.Answered(responseWith(bindings)),
                            Duration.ofMillis(millis),
                            overlapped = !ranAlone,
                            othersWaiting = othersWaiting,
                        ),
                    )
                }

            fun SnmpAgentConcurrency.growTo(requests: Int) {
                answer(20, ranAlone = true)
                while (limit < requests) answer(20)
            }

            describe("SnmpAgentConcurrency") {
                it("starts with one request in flight") { limit().limit shouldBe 1 }

                it("allows more requests while response times stay at the unloaded time") {
                    val limit = limit()

                    limit.answer(50, ranAlone = true)
                    limit.answer(52, count = 7)

                    limit.limit shouldBe 2
                }

                it("keeps one request in flight while no others wait") {
                    val limit = limit()

                    limit.answer(50, count = 32, ranAlone = true, othersWaiting = false)

                    limit.limit shouldBe 1
                }

                it("allows fewer requests once response times grow with them") {
                    val limit = limit()
                    limit.growTo(2)

                    limit.answer(40, count = 8)

                    limit.limit shouldBe 1
                }

                it("lowers the limit in proportion to the growth in response time") {
                    val limit = limit()
                    limit.growTo(8)

                    limit.answer(80, count = 16)

                    limit.limit shouldBe 2
                }

                it("compares response times with the unloaded time of similar requests") {
                    val limit = limit()
                    limit.answer(10, ranAlone = true, bindings = 1)
                    limit.answer(100, ranAlone = true, bindings = 50)

                    limit.answer(100, count = 8, bindings = 50)

                    limit.limit shouldBe 2
                }

                it("waits before trying a congested limit again") {
                    val clock = MutableClock()
                    val limit = limit(clock)
                    limit.growTo(2)
                    limit.answer(40, count = 8)

                    limit.answer(20, count = 32, ranAlone = true)
                    val waiting = limit.limit
                    clock.advance(probeBackoff.initial)
                    limit.answer(20, count = 8, ranAlone = true)

                    waiting shouldBe 1
                    limit.limit shouldBe 2
                }

                it("waits longer each time the same limit proves congested") {
                    val clock = MutableClock()
                    val limit = limit(clock)
                    limit.growTo(2)
                    limit.answer(40, count = 8)
                    clock.advance(probeBackoff.initial)
                    limit.answer(20, count = 8, ranAlone = true)
                    limit.answer(40, count = 8)

                    clock.advance(probeBackoff.initial)
                    limit.answer(20, count = 8, ranAlone = true)

                    limit.limit shouldBe 1
                }

                it("halves the limit when a request goes unanswered alongside others") {
                    val limit = limit()
                    limit.growTo(6)

                    limit.handle(dropped)

                    limit.limit shouldBe 3
                }
            }
        },
    )
