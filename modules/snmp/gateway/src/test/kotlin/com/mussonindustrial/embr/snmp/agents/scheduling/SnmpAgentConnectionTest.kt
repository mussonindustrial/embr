package com.mussonindustrial.embr.snmp.agents.scheduling

import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentConnection.Admission
import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentConnection.State
import com.mussonindustrial.embr.snmp.testing.CountingReconnectListener
import com.mussonindustrial.embr.snmp.testing.MutableClock
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class SnmpAgentConnectionTest :
    DescribeSpec(
        {
            fun connectionAfterUnanswered(clock: MutableClock, unanswered: Int) =
                SnmpAgentConnection(clock).apply {
                    recordResponse()
                    repeat(unanswered) { recordNoResponse(Admission.ADMITTED) }
                }

            fun waitingConnection(clock: MutableClock) =
                connectionAfterUnanswered(
                    clock,
                    SnmpAgentConnection.UNANSWERED_REQUESTS_BEFORE_WAIT,
                )

            describe("SnmpAgentConnection") {
                it("reports Connecting until the agent first answers") {
                    val connection = SnmpAgentConnection(MutableClock())
                    connection.state shouldBe State.CONNECTING

                    connection.recordResponse()

                    connection.state shouldBe State.CONNECTED
                }

                it("stays connected while fewer requests than the limit go unanswered") {
                    val connection =
                        connectionAfterUnanswered(
                            MutableClock(),
                            SnmpAgentConnection.UNANSWERED_REQUESTS_BEFORE_WAIT - 1,
                        )

                    connection.state shouldBe State.CONNECTED
                    connection.admit(mayReconnect = false) shouldBe Admission.ADMITTED
                }

                it("waits to reconnect and rejects requests once the limit goes unanswered") {
                    val connection = waitingConnection(MutableClock())

                    connection.state shouldBe State.RECONNECT_WAIT
                    connection.admit(mayReconnect = true) shouldBe Admission.REJECTED
                }

                it("admits a single reconnect attempt once the wait has elapsed") {
                    val clock = MutableClock()
                    val connection = waitingConnection(clock)

                    clock.advance(SnmpAgentConnection.INITIAL_RECONNECT_WAIT)

                    connection.admit(mayReconnect = true) shouldBe Admission.RECONNECT_ATTEMPT
                    connection.state shouldBe State.RECONNECTING
                    connection.admit(mayReconnect = true) shouldBe Admission.REJECTED
                }

                it("never lets a request that may not reconnect make the attempt") {
                    val clock = MutableClock()
                    val connection = waitingConnection(clock)
                    clock.advance(SnmpAgentConnection.INITIAL_RECONNECT_WAIT)

                    connection.admit(mayReconnect = false) shouldBe Admission.REJECTED
                    connection.admit(mayReconnect = true) shouldBe Admission.RECONNECT_ATTEMPT
                }

                it("reconnects when the attempt is answered") {
                    val clock = MutableClock()
                    val connection = waitingConnection(clock)
                    clock.advance(SnmpAgentConnection.INITIAL_RECONNECT_WAIT)
                    connection.admit(mayReconnect = true)

                    connection.recordResponse()

                    connection.state shouldBe State.CONNECTED
                    connection.admit(mayReconnect = false) shouldBe Admission.ADMITTED
                }

                it("doubles the wait when the attempt goes unanswered") {
                    val clock = MutableClock()
                    val connection = waitingConnection(clock)
                    clock.advance(SnmpAgentConnection.INITIAL_RECONNECT_WAIT)
                    val attempt = connection.admit(mayReconnect = true)

                    connection.recordNoResponse(attempt)
                    clock.advance(SnmpAgentConnection.INITIAL_RECONNECT_WAIT)

                    connection.state shouldBe State.RECONNECT_WAIT
                    connection.admit(mayReconnect = true) shouldBe Admission.REJECTED
                    clock.advance(SnmpAgentConnection.INITIAL_RECONNECT_WAIT)
                    connection.admit(mayReconnect = true) shouldBe Admission.RECONNECT_ATTEMPT
                }

                it("tells listeners once when the agent answers again after a wait") {
                    val clock = MutableClock()
                    val connection = waitingConnection(clock)
                    val listener = CountingReconnectListener()
                    connection.addReconnectListener(listener)
                    clock.advance(SnmpAgentConnection.INITIAL_RECONNECT_WAIT)
                    connection.admit(mayReconnect = true)

                    connection.recordResponse()
                    connection.recordResponse()

                    listener.reconnections shouldBe 1
                }
            }
        },
    )
