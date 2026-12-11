package com.mussonindustrial.embr.snmp.agents.scheduling

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.testing.FakeAgent
import com.mussonindustrial.embr.snmp.testing.TEST_LOGGER
import com.mussonindustrial.embr.snmp.util.Backoff
import com.mussonindustrial.embr.snmp.util.allOf
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.longs.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.time.Clock
import java.time.Duration
import java.time.Instant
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

            val concurrent = SnmpAgentRequestScheduler.Limits(initialInFlight = 2, maxInFlight = 2)

            fun getRequest(oid: String) =
                PDU().apply {
                    type = PDU.GET
                    add(VariableBinding(OID(oid)))
                }

            fun FakeAgent.withValues(vararg oids: String) = apply {
                oids.forEach { mib[OID(it)] = Integer32(1) }
            }

            fun List<CompletableFuture<RequestOutcome>>.awaitAll() =
                CompletableFuture.allOf(*toTypedArray()).get(10, TimeUnit.SECONDS)

            describe("SnmpAgentRequestScheduler") {
                it("never exceeds the in-flight limit") {
                    val agent = FakeAgent().withValues("1.3.6.1.1.0")
                    agent.responseDelay = Duration.ofMillis(20)
                    val scheduler = scheduler(agent, concurrent)

                    List(10) {
                            scheduler.send(
                                getRequest("1.3.6.1.1.0"),
                                agent.readTarget,
                                RequestUrgency(RequestPriority.INTERACTIVE),
                            )
                        }
                        .awaitAll()

                    agent.peakConcurrentRequests shouldBeLessThanOrEqual 2
                    agent.requests.size shouldBe 10
                }

                it("sends more requests at once to an agent that answers them in parallel") {
                    val agent = FakeAgent().withValues("1.3.6.1.1.0")
                    agent.responseDelay = Duration.ofMillis(30)
                    val scheduler = scheduler(agent)

                    List(80) {
                            scheduler.send(
                                getRequest("1.3.6.1.1.0"),
                                agent.readTarget,
                                RequestUrgency.INTERACTIVE,
                            )
                        }
                        .awaitAll()

                    agent.peakConcurrentRequests shouldBeGreaterThan 2
                    scheduler.maxInFlight shouldBeGreaterThan 2
                }

                it("keeps one request in flight to an agent that answers one at a time") {
                    val agent = FakeAgent().withValues("1.3.6.1.1.0")
                    agent.answersOneAtATime = true
                    agent.responseDelay = Duration.ofMillis(30)
                    val scheduler = scheduler(agent)

                    List(40) {
                            scheduler.send(
                                getRequest("1.3.6.1.1.0"),
                                agent.readTarget,
                                RequestUrgency.INTERACTIVE,
                            )
                        }
                        .awaitAll()

                    agent.peakConcurrentRequests shouldBeLessThanOrEqual 2
                    scheduler.maxInFlight shouldBe 1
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
                                RequestUrgency(RequestPriority.INTERACTIVE),
                            ),
                            scheduler.send(
                                getRequest("1.3.6.1.3.0"),
                                agent.readTarget,
                                RequestUrgency(RequestPriority.BACKGROUND),
                            ),
                            scheduler.send(
                                getRequest("1.3.6.1.2.0"),
                                agent.readTarget,
                                RequestUrgency(RequestPriority.INTERACTIVE),
                            ),
                        )
                        .awaitAll()

                    agent.requestedOids() shouldContainExactly
                        listOf("1.3.6.1.1.0", "1.3.6.1.2.0", "1.3.6.1.3.0")
                }

                it("sends polls after interactive requests") {
                    val agent = FakeAgent().withValues("1.3.6.1.1.0", "1.3.6.1.2.0", "1.3.6.1.3.0")
                    agent.responseDelay = Duration.ofMillis(50)
                    val scheduler =
                        scheduler(agent, SnmpAgentRequestScheduler.Limits(maxInFlight = 1))

                    listOf(
                            scheduler.send(
                                getRequest("1.3.6.1.1.0"),
                                agent.readTarget,
                                RequestUrgency.INTERACTIVE,
                            ),
                            scheduler.send(
                                getRequest("1.3.6.1.3.0"),
                                agent.readTarget,
                                RequestUrgency(RequestPriority.POLL, Instant.now()),
                            ),
                            scheduler.send(
                                getRequest("1.3.6.1.2.0"),
                                agent.readTarget,
                                RequestUrgency.INTERACTIVE,
                            ),
                        )
                        .awaitAll()

                    agent.requestedOids() shouldContainExactly
                        listOf("1.3.6.1.1.0", "1.3.6.1.2.0", "1.3.6.1.3.0")
                }

                it("sends the poll with the earliest deadline first") {
                    val agent =
                        FakeAgent()
                            .withValues("1.3.6.1.1.0", "1.3.6.1.2.0", "1.3.6.1.3.0", "1.3.6.1.4.0")
                    agent.responseDelay = Duration.ofMillis(50)
                    val scheduler =
                        scheduler(agent, SnmpAgentRequestScheduler.Limits(maxInFlight = 1))
                    val now = Instant.now()

                    fun poll(oid: String, deadlineSeconds: Long) =
                        scheduler.send(
                            getRequest(oid),
                            agent.readTarget,
                            RequestUrgency(RequestPriority.POLL, now.plusSeconds(deadlineSeconds)),
                        )

                    listOf(
                            poll("1.3.6.1.1.0", 0),
                            poll("1.3.6.1.4.0", 3),
                            poll("1.3.6.1.2.0", 1),
                            poll("1.3.6.1.3.0", 2),
                        )
                        .awaitAll()

                    agent.requestedOids() shouldContainExactly
                        listOf("1.3.6.1.1.0", "1.3.6.1.2.0", "1.3.6.1.3.0", "1.3.6.1.4.0")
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
                                RequestUrgency(RequestPriority.BACKGROUND),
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
                                reconnectBackoff =
                                    Backoff(Duration.ofMillis(50), Duration.ofSeconds(60)),
                            ),
                            reconnectProbe = Oid.parse("1.3.6.1.2.0"),
                        )
                    List(SnmpAgentProfile.UNANSWERED_REQUESTS_BEFORE_RECONNECT) {
                            scheduler.send(
                                getRequest("1.3.6.1.1.0"),
                                agent.readTarget,
                                RequestUrgency(RequestPriority.INTERACTIVE),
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

                    List(SnmpAgentProfile.UNANSWERED_REQUESTS_BEFORE_RECONNECT) {
                            scheduler.send(
                                getRequest("1.3.6.1.1.0"),
                                agent.readTarget,
                                RequestUrgency(RequestPriority.INTERACTIVE),
                            )
                        }
                        .awaitAll()
                    val rejected =
                        scheduler
                            .send(
                                getRequest("1.3.6.1.1.0"),
                                agent.readTarget,
                                RequestUrgency(RequestPriority.INTERACTIVE),
                            )
                            .get(1, TimeUnit.SECONDS)

                    rejected shouldBe RequestOutcome.NotSent
                    scheduler.connection.state shouldBe SnmpAgentConnection.State.RECONNECT_WAIT
                    agent.requests.size shouldBe
                        SnmpAgentProfile.UNANSWERED_REQUESTS_BEFORE_RECONNECT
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
                                RequestUrgency(RequestPriority.INTERACTIVE),
                            )
                            .get(5, TimeUnit.SECONDS)
                    agent.failsToSend = false
                    val answered =
                        scheduler
                            .send(
                                getRequest("1.3.6.1.1.0"),
                                agent.readTarget,
                                RequestUrgency(RequestPriority.INTERACTIVE),
                            )
                            .get(5, TimeUnit.SECONDS)

                    failed shouldBe RequestOutcome.NotSent
                    answered
                        .shouldBeInstanceOf<RequestOutcome.Answered>()
                        .response
                        .errorStatus shouldBe PDU.noError
                    scheduler.connection.state shouldBe SnmpAgentConnection.State.CONNECTED
                }

                it("reports whether the agent answered other requests while one went unanswered") {
                    val agent = FakeAgent().withValues("1.3.6.1.1.0", "1.3.6.1.2.0")
                    agent.unansweredOids += OID("1.3.6.1.2.0")
                    agent.timeout = Duration.ofMillis(200)
                    val scheduler = scheduler(agent, concurrent)

                    val dropped =
                        scheduler.send(
                            getRequest("1.3.6.1.2.0"),
                            agent.readTarget,
                            RequestUrgency(RequestPriority.INTERACTIVE),
                        )
                    val answered =
                        scheduler.send(
                            getRequest("1.3.6.1.1.0"),
                            agent.readTarget,
                            RequestUrgency(RequestPriority.INTERACTIVE),
                        )
                    listOf(dropped, answered).awaitAll()
                    val alone =
                        scheduler
                            .send(
                                getRequest("1.3.6.1.2.0"),
                                agent.readTarget,
                                RequestUrgency(RequestPriority.INTERACTIVE),
                            )
                            .get(5, TimeUnit.SECONDS)

                    dropped.get() shouldBe RequestOutcome.Unanswered(agentAnsweredMeanwhile = true)
                    alone shouldBe RequestOutcome.Unanswered(agentAnsweredMeanwhile = false)
                }

                it(
                    "does not count unanswered requests toward reconnecting while the agent answers others",
                ) {
                    val agent = FakeAgent().withValues("1.3.6.1.1.0", "1.3.6.1.2.0")
                    agent.unansweredOids += OID("1.3.6.1.2.0")
                    agent.timeout = Duration.ofMillis(100)
                    val scheduler = scheduler(agent, concurrent)

                    repeat(SnmpAgentProfile.UNANSWERED_REQUESTS_BEFORE_RECONNECT) {
                        listOf(
                                scheduler.send(
                                    getRequest("1.3.6.1.2.0"),
                                    agent.readTarget,
                                    RequestUrgency(RequestPriority.INTERACTIVE),
                                ),
                                scheduler.send(
                                    getRequest("1.3.6.1.1.0"),
                                    agent.readTarget,
                                    RequestUrgency(RequestPriority.INTERACTIVE),
                                ),
                            )
                            .awaitAll()
                    }

                    scheduler.connection.state shouldBe SnmpAgentConnection.State.CONNECTED
                }

                it(
                    "retries alone and sends fewer at once when the agent drops concurrent requests",
                ) {
                    val agent = FakeAgent().withValues("1.3.6.1.1.0", "1.3.6.1.2.0")
                    agent.dropsConcurrentRequests = true
                    agent.responseDelay = Duration.ofMillis(20)
                    agent.timeout = Duration.ofMillis(50)
                    val scheduler = scheduler(agent, concurrent)

                    val outcomes =
                        listOf("1.3.6.1.1.0", "1.3.6.1.2.0").map {
                            scheduler.send(
                                getRequest(it),
                                agent.readTarget,
                                RequestUrgency.INTERACTIVE,
                            )
                        }
                    outcomes.awaitAll()

                    outcomes.forEach { it.get().shouldBeInstanceOf<RequestOutcome.Answered>() }
                    scheduler.maxInFlight shouldBe 1
                    scheduler.connection.state shouldBe SnmpAgentConnection.State.CONNECTED
                }

                it("does not retry a request that never overlapped another") {
                    val agent = FakeAgent().withValues("1.3.6.1.1.0")
                    agent.isReachable = false
                    val scheduler = scheduler(agent)

                    scheduler
                        .send(
                            getRequest("1.3.6.1.1.0"),
                            agent.readTarget,
                            RequestUrgency.INTERACTIVE,
                        )
                        .get(5, TimeUnit.SECONDS)

                    agent.requests.size shouldBe 1
                }

                it("does not count tentative requests toward reconnecting") {
                    val agent = FakeAgent().withValues("1.3.6.1.1.0")
                    agent.isReachable = false
                    val scheduler = scheduler(agent)

                    List(SnmpAgentProfile.UNANSWERED_REQUESTS_BEFORE_RECONNECT) {
                            scheduler.send(
                                getRequest("1.3.6.1.1.0"),
                                agent.readTarget,
                                RequestUrgency(RequestPriority.INTERACTIVE),
                                isTentative = true,
                            )
                        }
                        .awaitAll()

                    scheduler.connection.isAdmittingRequests shouldBe true
                }
            }
        },
    )
