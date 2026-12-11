package com.mussonindustrial.embr.snmp.agents.scheduling

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentConnection.State
import com.mussonindustrial.embr.snmp.testing.CountingReconnectListener
import com.mussonindustrial.embr.snmp.testing.MutableClock
import com.mussonindustrial.embr.snmp.util.Backoff
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import java.time.Duration

class SnmpAgentConnectionTest :
    DescribeSpec(
        {
            val initialWait = Duration.ofSeconds(5)

            fun connection(clock: MutableClock) =
                SnmpAgentConnection(clock, Backoff(initialWait, Duration.ofSeconds(60)))

            fun waitingConnection(clock: MutableClock) =
                connection(clock).apply {
                    recordResponse()
                    repeat(SnmpAgentProfile.UNANSWERED_REQUESTS_BEFORE_RECONNECT) {
                        recordNoResponse()
                    }
                }

            describe("SnmpAgentConnection") {
                it("reports Connecting until the agent first answers") {
                    val connection = connection(MutableClock())
                    connection.state shouldBe State.CONNECTING

                    connection.recordResponse()

                    connection.state shouldBe State.CONNECTED
                }

                it("keeps admitting requests while fewer than the limit go unanswered") {
                    val connection = connection(MutableClock())
                    connection.recordResponse()

                    repeat(SnmpAgentProfile.UNANSWERED_REQUESTS_BEFORE_RECONNECT - 1) {
                        connection.recordNoResponse()
                    }

                    connection.state shouldBe State.CONNECTED
                    connection.isAdmittingRequests shouldBe true
                }

                it("stops admitting requests and waits once the limit goes unanswered") {
                    val connection = waitingConnection(MutableClock())

                    connection.state shouldBe State.RECONNECT_WAIT
                    connection.isAdmittingRequests shouldBe false
                    connection.timeUntilReconnect() shouldBe initialWait
                }

                it("begins a single reconnect once the wait has elapsed") {
                    val clock = MutableClock()
                    val connection = waitingConnection(clock)
                    connection.beginReconnect() shouldBe false

                    clock.advance(initialWait)

                    connection.beginReconnect() shouldBe true
                    connection.state shouldBe State.RECONNECTING
                    connection.beginReconnect() shouldBe false
                    connection.timeUntilReconnect().shouldBeNull()
                }

                it("reconnects when the reconnect is answered") {
                    val clock = MutableClock()
                    val connection = waitingConnection(clock)
                    clock.advance(initialWait)
                    connection.beginReconnect()

                    connection.recordResponse()

                    connection.state shouldBe State.CONNECTED
                    connection.isAdmittingRequests shouldBe true
                }

                it("doubles the wait when the reconnect goes unanswered") {
                    val clock = MutableClock()
                    val connection = waitingConnection(clock)
                    clock.advance(initialWait)
                    connection.beginReconnect()

                    connection.recordReconnectFailed()

                    connection.state shouldBe State.RECONNECT_WAIT
                    connection.timeUntilReconnect() shouldBe initialWait.multipliedBy(2)
                }

                it("tells listeners once when the agent answers again after a wait") {
                    val clock = MutableClock()
                    val connection = waitingConnection(clock)
                    val listener = CountingReconnectListener()
                    connection.addReconnectListener(listener)
                    clock.advance(initialWait)
                    connection.beginReconnect()

                    connection.recordResponse()
                    connection.recordResponse()

                    listener.reconnections shouldBe 1
                }
            }
        },
    )
