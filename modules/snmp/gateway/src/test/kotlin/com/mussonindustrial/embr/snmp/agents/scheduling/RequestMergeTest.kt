package com.mussonindustrial.embr.snmp.agents.scheduling

import com.mussonindustrial.embr.snmp.testing.FakeAgent
import com.mussonindustrial.embr.snmp.testing.TEST_LOGGER
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.time.Clock
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.snmp4j.PDU
import org.snmp4j.smi.Integer32
import org.snmp4j.smi.OID
import org.snmp4j.smi.VariableBinding

class RequestMergeTest :
    DescribeSpec(
        {
            val executor = Executors.newScheduledThreadPool(2)
            val mergesAnything =
                object : RequestMergePolicy {
                    override fun allows(requests: List<PDU>): Boolean = true
                }
            val mergesNothing =
                object : RequestMergePolicy {
                    override fun allows(requests: List<PDU>): Boolean = false
                }

            fun agent() =
                FakeAgent().apply {
                    (1..4).forEach { mib[OID("1.3.6.1.$it.0")] = Integer32(it) }
                    responseDelay = Duration.ofMillis(30)
                }

            fun FakeAgent.scheduler(policy: RequestMergePolicy) =
                SnmpAgentRequestScheduler(
                        this,
                        executor,
                        Clock.systemUTC(),
                        TEST_LOGGER,
                        SnmpAgentRequestScheduler.Limits(maxInFlight = 1),
                    )
                    .apply { mergePolicy = policy }

            fun get(oid: String) =
                PDU().apply {
                    type = PDU.GET
                    add(VariableBinding(OID(oid)))
                }

            fun SnmpAgentRequestScheduler.read(
                agent: FakeAgent,
                oid: String,
                urgency: RequestUrgency = RequestUrgency.INTERACTIVE,
            ) = send(get(oid), agent.readTarget, urgency, isMergeable = true)

            fun CompletableFuture<RequestOutcome>.value(): Int =
                get(10, TimeUnit.SECONDS)
                    .shouldBeInstanceOf<RequestOutcome.Answered>()
                    .response
                    .get(0)
                    .variable
                    .toInt()

            describe("Request merging") {
                it("merges queued GETs into one request and answers each caller") {
                    val agent = agent()
                    val scheduler = agent.scheduler(mergesAnything)

                    val reads = listOf(1, 2, 3, 4).map { scheduler.read(agent, "1.3.6.1.$it.0") }

                    reads.map { it.value() } shouldBe listOf(1, 2, 3, 4)
                    agent.requests.map { it.size() } shouldBe listOf(1, 3)
                    scheduler.mergedRequests shouldBe 2
                }

                it("asks for an OID once when several callers want it") {
                    val agent = agent()
                    val scheduler = agent.scheduler(mergesAnything)

                    val reads =
                        listOf("1.3.6.1.1.0", "1.3.6.1.2.0", "1.3.6.1.2.0").map {
                            scheduler.read(agent, it)
                        }

                    reads.map { it.value() } shouldBe listOf(1, 2, 2)
                    agent.requests.map { it.size() } shouldBe listOf(1, 1)
                }

                it("does not merge requests of different priorities") {
                    val agent = agent()
                    val scheduler = agent.scheduler(mergesAnything)

                    val reads =
                        listOf(
                            scheduler.read(agent, "1.3.6.1.1.0"),
                            scheduler.read(agent, "1.3.6.1.2.0"),
                            scheduler.read(
                                agent,
                                "1.3.6.1.3.0",
                                RequestUrgency(RequestPriority.POLL),
                            ),
                        )

                    reads.map { it.value() } shouldBe listOf(1, 2, 3)
                    agent.requests.size shouldBe 3
                }

                it("does not merge what the policy refuses") {
                    val agent = agent()
                    val scheduler = agent.scheduler(mergesNothing)

                    val reads = listOf(1, 2, 3).map { scheduler.read(agent, "1.3.6.1.$it.0") }

                    reads.map { it.value() } shouldBe listOf(1, 2, 3)
                    agent.requests.size shouldBe 3
                }

                it("sends the requests again separately when the merged request fails") {
                    val agent = agent()
                    agent.failingOids += OID("1.3.6.1.3.0")
                    val scheduler = agent.scheduler(mergesAnything)

                    val reads = listOf(1, 2, 3).map { scheduler.read(agent, "1.3.6.1.$it.0") }

                    reads[0].value() shouldBe 1
                    reads[1].value() shouldBe 2
                    reads[2]
                        .get(10, TimeUnit.SECONDS)
                        .shouldBeInstanceOf<RequestOutcome.Answered>()
                        .response
                        .errorStatus shouldBe PDU.genErr
                    agent.requests.map { it.size() } shouldBe listOf(1, 2, 1, 1)
                    scheduler.mergedRequests shouldBe 0
                }
            }
        },
    )
