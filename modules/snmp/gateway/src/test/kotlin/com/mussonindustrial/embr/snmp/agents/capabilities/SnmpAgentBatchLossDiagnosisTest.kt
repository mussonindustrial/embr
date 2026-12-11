package com.mussonindustrial.embr.snmp.agents.capabilities

import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.BatchUnansweredWhereSinglesAnswered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.LossAboveSize
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.OnlySingleOidsAnswered
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestOutcome
import com.mussonindustrial.embr.snmp.testing.handle
import com.mussonindustrial.embr.snmp.testing.requestCompleted
import com.mussonindustrial.embr.snmp.testing.responseWith
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainExactly

class SnmpAgentBatchLossDiagnosisTest :
    DescribeSpec(
        {
            fun answered(bindings: Int) =
                requestCompleted(RequestOutcome.Answered(responseWith(bindings)))

            describe("SnmpAgentBatchLossDiagnosis") {
                it("blames the binding count while the agent never answered as many") {
                    val diagnosis = SnmpAgentBatchLossDiagnosis()
                    diagnosis.handle(answered(1))

                    val handled =
                        diagnosis.handle(BatchUnansweredWhereSinglesAnswered(5000, bindings = 4))

                    handled.published shouldContainExactly listOf(OnlySingleOidsAnswered)
                }

                it("blames the size when the agent answered as many bindings in smaller replies") {
                    val diagnosis = SnmpAgentBatchLossDiagnosis()
                    val largest = responseWith(40)
                    diagnosis.handle(requestCompleted(RequestOutcome.Answered(largest)))

                    val handled =
                        diagnosis.handle(BatchUnansweredWhereSinglesAnswered(5000, bindings = 20))

                    handled.published shouldContainExactly listOf(LossAboveSize(largest.berLength))
                }

                it("blames the binding count when a reply of a delivered size was lost") {
                    val diagnosis = SnmpAgentBatchLossDiagnosis()
                    diagnosis.handle(answered(40))

                    val handled =
                        diagnosis.handle(BatchUnansweredWhereSinglesAnswered(100, bindings = 20))

                    handled.published shouldContainExactly listOf(OnlySingleOidsAnswered)
                }
            }
        },
    )
