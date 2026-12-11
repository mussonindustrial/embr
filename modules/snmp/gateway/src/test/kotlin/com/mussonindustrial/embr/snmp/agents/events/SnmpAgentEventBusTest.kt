package com.mussonindustrial.embr.snmp.agents.events

import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.AgentReconnected
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.AgentStarted
import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentHandlers.Companion.handlers
import com.mussonindustrial.embr.snmp.testing.MutableClock
import com.mussonindustrial.embr.snmp.testing.TEST_LOGGER
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

class SnmpAgentEventBusTest :
    DescribeSpec(
        {
            val heard = mutableListOf<String>()

            class Listener(val name: String, publishes: SnmpAgentEvent? = null) :
                SnmpAgentEventHandler {
                override val handlers =
                    handlers(this) {
                        on<AgentStarted> {
                            heard += name
                            publishes?.let { publish(it) }
                        }
                        on<AgentReconnected> { heard += "$name reconnected" }
                    }
            }

            class GetBulkOwner(private val because: String? = "a test") : SnmpAgentStateOwner {
                val getBulk = SnmpAgentState(SnmpAgentStateKey.GETBULK, true)
                override val owns = listOf(getBulk)
                override val handlers =
                    handlers(this) { on<AgentStarted> { update(getBulk, false, because) } }
            }

            class Trespasser : SnmpAgentEventHandler {
                val getBulk = SnmpAgentState(SnmpAgentStateKey.GETBULK, true)
                override val handlers =
                    handlers(this) { on<AgentStarted> { update(getBulk, false, "a test") } }
            }

            class Undeclared : SnmpAgentStateOwner {
                val getBulk = SnmpAgentState(SnmpAgentStateKey.GETBULK, true)
                override val owns = emptyList<SnmpAgentState<*>>()
                override val handlers =
                    handlers(this) { on<AgentStarted> { update(getBulk, false, "a test") } }
            }

            class Duplicate : SnmpAgentEventHandler {
                override val handlers =
                    handlers(this) {
                        on<AgentStarted> {}
                        on<AgentStarted> {}
                    }
            }

            fun bus(vararg handlers: SnmpAgentEventHandler, log: SnmpAgentAdaptationLog? = null) =
                SnmpAgentEventBus(log ?: SnmpAgentAdaptationLog(MutableClock(), TEST_LOGGER))
                    .apply {
                        handlers.forEach { register(it) }
                    }

            beforeEach { heard.clear() }

            describe("SnmpAgentEventBus") {
                it("gives an event to every handler of its type") {
                    bus(Listener("first"), Listener("second")).publish(AgentStarted)

                    heard shouldContainExactly listOf("first", "second")
                }

                it("handles published events after the event that caused them") {
                    val bus = bus(Listener("first", AgentReconnected), Listener("second"))

                    bus.publish(AgentStarted)

                    heard shouldContainExactly
                        listOf("first", "second", "first reconnected", "second reconnected")
                }

                it("updates owned state and logs the adaptation with its reason") {
                    val log = SnmpAgentAdaptationLog(MutableClock(), TEST_LOGGER)
                    val owner = GetBulkOwner()

                    bus(owner, log = log).publish(AgentStarted)

                    owner.getBulk.value shouldBe false
                    log.count shouldBe 1
                    log.latest?.adaptation?.description shouldBe
                        "GETBULK support: true → false because a test"
                }

                it("updates owned state without logging when no reason is given") {
                    val log = SnmpAgentAdaptationLog(MutableClock(), TEST_LOGGER)
                    val owner = GetBulkOwner(because = null)

                    bus(owner, log = log).publish(AgentStarted)

                    owner.getBulk.value shouldBe false
                    log.count shouldBe 0
                }

                it("refuses a second owner of the same state") {
                    val bus = bus(GetBulkOwner())

                    shouldThrow<IllegalStateException> { bus.register(GetBulkOwner()) }
                }

                it("refuses an update from a handler that owns no state") {
                    shouldThrow<IllegalStateException> { bus(Trespasser()).publish(AgentStarted) }
                }

                it("refuses an update to state the owner does not declare") {
                    shouldThrow<IllegalStateException> { bus(Undeclared()).publish(AgentStarted) }
                }

                it("refuses two handlers for one event type in one handler set") {
                    shouldThrow<IllegalStateException> { Duplicate() }
                }
            }
        },
    )
