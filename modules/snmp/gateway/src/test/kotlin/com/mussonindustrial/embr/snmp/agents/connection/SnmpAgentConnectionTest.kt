package com.mussonindustrial.embr.snmp.agents.connection

import com.mussonindustrial.embr.snmp.agents.connection.SnmpAgentConnection.State
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.AgentReconnected
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ReconnectAttempted
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ReconnectProbeAnswered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ReconnectProbeUnanswered
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ReconnectWaitStarted
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentStateKey
import com.mussonindustrial.embr.snmp.agents.scheduling.RequestOutcome
import com.mussonindustrial.embr.snmp.testing.MutableClock
import com.mussonindustrial.embr.snmp.testing.handle
import com.mussonindustrial.embr.snmp.testing.requestCompleted
import com.mussonindustrial.embr.snmp.testing.responseWith
import com.mussonindustrial.embr.snmp.util.Backoff
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import java.time.Duration

class SnmpAgentConnectionTest :
    DescribeSpec(
        {
            val initialWait = Duration.ofSeconds(5)
            val answered = requestCompleted(RequestOutcome.Answered(responseWith(1)))
            val unanswered = requestCompleted(RequestOutcome.Unanswered(false))
            val limit = SnmpAgentConnection.UNANSWERED_REQUESTS_BEFORE_RECONNECT

            fun connection(clock: MutableClock) =
                SnmpAgentConnection(clock, Backoff(initialWait, Duration.ofSeconds(60)))

            fun waitingConnection(clock: MutableClock) =
                connection(clock).apply {
                    handle(answered)
                    repeat(limit) { handle(unanswered) }
                }

            describe("SnmpAgentConnection") {
                it("reports Connecting until the agent first answers") {
                    val connection = connection(MutableClock())
                    connection.state shouldBe State.CONNECTING

                    connection.handle(answered)

                    connection.state shouldBe State.CONNECTED
                }

                it("keeps admitting requests while fewer than the limit go unanswered") {
                    val connection = connection(MutableClock())
                    connection.handle(answered)

                    repeat(limit - 1) { connection.handle(unanswered) }

                    connection.state shouldBe State.CONNECTED
                    connection.isAdmittingRequests shouldBe true
                }

                it("ignores tentative requests and requests lost while the agent answered others") {
                    val connection = connection(MutableClock())
                    connection.handle(answered)

                    repeat(limit) {
                        connection.handle(
                            requestCompleted(RequestOutcome.Unanswered(false), isTentative = true),
                            requestCompleted(RequestOutcome.Unanswered(true)),
                        )
                    }

                    connection.state shouldBe State.CONNECTED
                }

                it("stops admitting requests and waits once the limit goes unanswered") {
                    val connection = connection(MutableClock())
                    connection.handle(answered)
                    repeat(limit - 1) { connection.handle(unanswered) }

                    val handled = connection.handle(unanswered)

                    connection.state shouldBe State.RECONNECT_WAIT
                    connection.isAdmittingRequests shouldBe false
                    connection.timeUntilReconnect() shouldBe initialWait
                    handled.published shouldContainExactly listOf(ReconnectWaitStarted)
                    handled.changes.single().key shouldBe SnmpAgentStateKey.CONNECTION
                }

                it("begins a single reconnect once the wait has elapsed") {
                    val clock = MutableClock()
                    val connection = waitingConnection(clock)
                    connection.handle(ReconnectAttempted)
                    val early = connection.state

                    clock.advance(initialWait)
                    connection.handle(ReconnectAttempted)

                    early shouldBe State.RECONNECT_WAIT
                    connection.state shouldBe State.RECONNECTING
                    connection.timeUntilReconnect().shouldBeNull()
                }

                it("reconnects and says so once when the reconnect probe answers") {
                    val clock = MutableClock()
                    val connection = waitingConnection(clock)
                    clock.advance(initialWait)
                    connection.handle(ReconnectAttempted)

                    val handled = connection.handle(ReconnectProbeAnswered, answered)

                    connection.state shouldBe State.CONNECTED
                    connection.isAdmittingRequests shouldBe true
                    handled.published shouldContainExactly listOf(AgentReconnected)
                }

                it("doubles the wait when the reconnect probe goes unanswered") {
                    val clock = MutableClock()
                    val connection = waitingConnection(clock)
                    clock.advance(initialWait)
                    connection.handle(ReconnectAttempted)

                    val handled = connection.handle(ReconnectProbeUnanswered)

                    connection.state shouldBe State.RECONNECT_WAIT
                    connection.timeUntilReconnect() shouldBe initialWait.multipliedBy(2)
                    handled.published shouldContain ReconnectWaitStarted
                }
            }
        },
    )
