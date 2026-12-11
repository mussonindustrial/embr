package com.mussonindustrial.embr.snmp.agents.scheduling

import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.testing.FakeAgent
import com.mussonindustrial.embr.snmp.testing.TEST_LOGGER
import com.mussonindustrial.embr.snmp.util.allOf
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.longs.shouldBeLessThan
import io.kotest.matchers.shouldBe
import java.time.Clock
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.snmp4j.PDU
import org.snmp4j.smi.Integer32
import org.snmp4j.smi.OID
import org.snmp4j.smi.VariableBinding

class SnmpAgentRequestSchedulerTest :
    DescribeSpec(
        {
            val executor = Executors.newScheduledThreadPool(2)

            fun scheduler(
                agent: FakeAgent,
                limits: SnmpAgentRequestScheduler.Limits = SnmpAgentRequestScheduler.Limits(),
            ) = SnmpAgentRequestScheduler(agent, executor, Clock.systemUTC(), TEST_LOGGER, limits)

            fun getRequest(oid: String) =
                PDU().apply {
                    type = PDU.GET
                    add(VariableBinding(OID(oid)))
                }

            fun FakeAgent.withValues(vararg oids: String) = apply {
                oids.forEach { mib[OID(it)] = Integer32(1) }
            }

            fun List<CompletableFuture<PDU?>>.awaitAll() =
                CompletableFuture.allOf(*toTypedArray()).get(10, TimeUnit.SECONDS)

            describe("SnmpAgentRequestScheduler") {
                it("never exceeds the in-flight limit") {
                    val agent = FakeAgent().withValues("1.3.6.1.1.0")
                    agent.responseDelay = Duration.ofMillis(20)
                    val scheduler =
                        scheduler(agent, SnmpAgentRequestScheduler.Limits(maxInFlight = 2))

                    List(10) {
                            scheduler.send(
                                getRequest("1.3.6.1.1.0"),
                                agent.readTarget,
                                RequestPriority.INTERACTIVE,
                            )
                        }
                        .awaitAll()

                    agent.peakConcurrentRequests shouldBeLessThanOrEqual 2
                    agent.requests.size shouldBe 10
                }

                it("sends queued interactive requests before background requests") {
                    val agent = FakeAgent().withValues("1.3.6.1.1.0", "1.3.6.1.2.0", "1.3.6.1.3.0")
                    agent.responseDelay = Duration.ofMillis(50)
                    val scheduler =
                        scheduler(agent, SnmpAgentRequestScheduler.Limits(maxInFlight = 1))

                    listOf(
                            scheduler.send(
                                getRequest("1.3.6.1.1.0"),
                                agent.readTarget,
                                RequestPriority.INTERACTIVE,
                            ),
                            scheduler.send(
                                getRequest("1.3.6.1.3.0"),
                                agent.readTarget,
                                RequestPriority.BACKGROUND,
                            ),
                            scheduler.send(
                                getRequest("1.3.6.1.2.0"),
                                agent.readTarget,
                                RequestPriority.INTERACTIVE,
                            ),
                        )
                        .awaitAll()

                    agent.requestedOids() shouldContainExactly
                        listOf("1.3.6.1.1.0", "1.3.6.1.2.0", "1.3.6.1.3.0")
                }

                it("spaces background requests by the minimum interval") {
                    val agent = FakeAgent().withValues("1.3.6.1.1.0")
                    val interval = Duration.ofMillis(100)
                    val scheduler =
                        scheduler(
                            agent,
                            SnmpAgentRequestScheduler.Limits(minBackgroundInterval = interval),
                        )

                    val started = System.nanoTime()
                    List(3) {
                            scheduler.send(
                                getRequest("1.3.6.1.1.0"),
                                agent.readTarget,
                                RequestPriority.BACKGROUND,
                            )
                        }
                        .awaitAll()

                    interval.multipliedBy(2).toNanos() shouldBeLessThan System.nanoTime() - started
                }

                it("reconnects by itself with the probe once the wait has passed") {
                    val agent = FakeAgent().withValues("1.3.6.1.1.0", "1.3.6.1.2.0")
                    agent.isReachable = false
                    val scheduler =
                        SnmpAgentRequestScheduler(
                            agent,
                            executor,
                            Clock.systemUTC(),
                            TEST_LOGGER,
                            SnmpAgentRequestScheduler.Limits(
                                initialReconnectWait = Duration.ofMillis(50),
                            ),
                            reconnectProbe = Oid.parse("1.3.6.1.2.0"),
                        )
                    List(SnmpAgentConnection.UNANSWERED_REQUESTS_BEFORE_WAIT) {
                            scheduler.send(
                                getRequest("1.3.6.1.1.0"),
                                agent.readTarget,
                                RequestPriority.INTERACTIVE,
                            )
                        }
                        .awaitAll()

                    agent.isReachable = true
                    val deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos()
                    while (
                        scheduler.connection.state != SnmpAgentConnection.State.CONNECTED &&
                            System.nanoTime() < deadline
                    ) {
                        Thread.sleep(10)
                    }

                    scheduler.connection.state shouldBe SnmpAgentConnection.State.CONNECTED
                    agent.requestedOids().last() shouldBe "1.3.6.1.2.0"
                }

                it("fails requests immediately while the agent is unreachable") {
                    val agent = FakeAgent().withValues("1.3.6.1.1.0")
                    agent.isReachable = false
                    val scheduler = scheduler(agent)

                    List(SnmpAgentConnection.UNANSWERED_REQUESTS_BEFORE_WAIT) {
                            scheduler.send(
                                getRequest("1.3.6.1.1.0"),
                                agent.readTarget,
                                RequestPriority.INTERACTIVE,
                            )
                        }
                        .awaitAll()
                    val rejected =
                        scheduler
                            .send(
                                getRequest("1.3.6.1.1.0"),
                                agent.readTarget,
                                RequestPriority.INTERACTIVE,
                            )
                            .get(1, TimeUnit.SECONDS)

                    rejected shouldBe null
                    scheduler.connection.state shouldBe SnmpAgentConnection.State.RECONNECT_WAIT
                    agent.requests.size shouldBe SnmpAgentConnection.UNANSWERED_REQUESTS_BEFORE_WAIT
                }

                it("frees the in-flight slot when the transport fails to send") {
                    val agent = FakeAgent().withValues("1.3.6.1.1.0")
                    val scheduler =
                        scheduler(agent, SnmpAgentRequestScheduler.Limits(maxInFlight = 1))
                    agent.failsToSend = true

                    val failed =
                        scheduler
                            .send(
                                getRequest("1.3.6.1.1.0"),
                                agent.readTarget,
                                RequestPriority.INTERACTIVE,
                            )
                            .get(5, TimeUnit.SECONDS)
                    agent.failsToSend = false
                    val answered =
                        scheduler
                            .send(
                                getRequest("1.3.6.1.1.0"),
                                agent.readTarget,
                                RequestPriority.INTERACTIVE,
                            )
                            .get(5, TimeUnit.SECONDS)

                    failed shouldBe null
                    answered?.errorStatus shouldBe PDU.noError
                }
            }
        },
    )
