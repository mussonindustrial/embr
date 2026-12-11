package com.mussonindustrial.embr.snmp.agents.scheduling

import com.mussonindustrial.embr.snmp.testing.MutableClock
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import java.time.Duration
import org.snmp4j.PDU

class SnmpAgentLoadTest :
    DescribeSpec(
        {
            val window = Duration.ofSeconds(60)
            val answered = RequestOutcome.Answered(PDU())
            val unanswered = RequestOutcome.Unanswered(agentAnsweredMeanwhile = false)

            fun load(clock: MutableClock) = SnmpAgentLoad(clock, window)

            fun MutableClock.afterWindow() = apply { advance(window) }

            describe("SnmpAgentLoad") {
                it("reports load as the share of request slots kept busy") {
                    val clock = MutableClock()
                    val load = load(clock)
                    clock.afterWindow()

                    load.recordRequest(answered, Duration.ofSeconds(30))

                    load.snapshot(requestSlots = 2).loadPercent shouldBe 25.0
                }

                it("counts the time spent waiting for unanswered requests as load") {
                    val clock = MutableClock()
                    val load = load(clock)
                    clock.afterWindow()

                    repeat(4) { load.recordRequest(unanswered, Duration.ofSeconds(15)) }

                    load.snapshot(requestSlots = 2).loadPercent shouldBe 50.0
                }

                it("never reports more than full load") {
                    val clock = MutableClock()
                    val load = load(clock)
                    clock.afterWindow()

                    repeat(10) { load.recordRequest(answered, Duration.ofSeconds(60)) }

                    load.snapshot(requestSlots = 2).loadPercent shouldBe 100.0
                }

                it("reports overload as the share of polls skipped or late") {
                    val load = load(MutableClock())

                    load.recordPoll(isOverloaded = false)
                    load.recordPoll(isOverloaded = false)
                    load.recordPoll(isOverloaded = true)
                    load.recordPoll(isOverloaded = false)

                    load.snapshot(requestSlots = 2).overloadPercent shouldBe 25.0
                }

                it("reports requests and timeouts per second, without refused requests") {
                    val clock = MutableClock()
                    val load = load(clock)
                    clock.afterWindow()

                    repeat(114) { load.recordRequest(answered, Duration.ofMillis(5)) }
                    repeat(6) { load.recordRequest(unanswered, Duration.ofMillis(5)) }
                    repeat(30) { load.recordRequest(RequestOutcome.NotSent, Duration.ZERO) }

                    load.snapshot(requestSlots = 2).requestsPerSecond shouldBe 2.0
                    load.snapshot(requestSlots = 2).timeoutsPerSecond shouldBe 0.1
                }

                it("measures request rates over the time since startup within the first window") {
                    val clock = MutableClock()
                    val load = load(clock)
                    clock.advance(Duration.ofSeconds(10))

                    repeat(20) { load.recordRequest(answered, Duration.ofMillis(5)) }

                    load.snapshot(requestSlots = 2).requestsPerSecond shouldBe 2.0
                }

                it("reports the mean and 95th percentile response time of answered requests") {
                    val load = load(MutableClock())

                    (1L..100L).forEach { load.recordRequest(answered, Duration.ofMillis(it)) }
                    load.recordRequest(unanswered, Duration.ofSeconds(10))

                    load.snapshot(requestSlots = 2).meanResponseMillis shouldBe
                        (50.5 plusOrMinus 0.001)
                    load.snapshot(requestSlots = 2).p95ResponseMillis shouldBe 95.0
                }

                it("forgets requests and polls older than the window") {
                    val clock = MutableClock()
                    val load = load(clock)
                    load.recordRequest(unanswered, Duration.ofSeconds(30))
                    load.recordPoll(isOverloaded = true)

                    clock.advance(window.plusSeconds(1))

                    load.snapshot(requestSlots = 2) shouldBe
                        SnmpAgentLoad.Snapshot(0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
                }
            }
        },
    )
