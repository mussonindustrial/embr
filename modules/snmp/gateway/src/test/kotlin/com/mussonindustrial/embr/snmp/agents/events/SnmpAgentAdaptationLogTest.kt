package com.mussonindustrial.embr.snmp.agents.events

import com.mussonindustrial.embr.snmp.testing.MutableClock
import com.mussonindustrial.embr.snmp.testing.TEST_LOGGER
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldEndWith

class SnmpAgentAdaptationLogTest :
    DescribeSpec(
        {
            fun adaptations(capacity: Int = 50) =
                SnmpAgentAdaptationLog(MutableClock(), TEST_LOGGER, capacity)

            fun quarantined(oid: String) =
                SnmpAgentAdaptation(
                    SnmpAgentStateKey.QUARANTINE,
                    "answering",
                    "held",
                    "a test",
                    oid,
                )

            val getBulkOff = SnmpAgentAdaptation(SnmpAgentStateKey.GETBULK, true, false, "a test")

            describe("SnmpAgentAdaptationLog") {
                it("logs every change of a key that is always logged") {
                    val adaptations = adaptations()

                    adaptations.record(getBulkOff)
                    adaptations.record(getBulkOff)

                    adaptations.entries() shouldHaveSize 2
                    adaptations.count shouldBe 2
                }

                it("collapses repeated changes of a key that collapses repeats") {
                    val adaptations = adaptations()

                    adaptations.record(quarantined("1.3.6.1.1.0"))
                    adaptations.record(quarantined("1.3.6.1.2.0"))

                    adaptations.entries() shouldHaveSize 1
                    adaptations.count shouldBe 2
                    adaptations.latest?.description.orEmpty() shouldEndWith "(×2)"
                }

                it("forgets the oldest entries past its capacity") {
                    val adaptations = adaptations(capacity = 2)

                    repeat(3) { adaptations.record(getBulkOff) }

                    adaptations.entries() shouldHaveSize 2
                    adaptations.count shouldBe 3
                }
            }
        },
    )
