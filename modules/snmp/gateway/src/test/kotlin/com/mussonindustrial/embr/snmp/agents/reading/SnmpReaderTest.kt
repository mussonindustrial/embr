package com.mussonindustrial.embr.snmp.agents.reading

import com.mussonindustrial.embr.snmp.agents.capabilities.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.values.SnmpError
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.agents.values.SnmpValue
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.testing.FAST_TUNING
import com.mussonindustrial.embr.snmp.testing.FakeAgent
import com.mussonindustrial.embr.snmp.testing.FakeAgentResponder
import com.mussonindustrial.embr.snmp.testing.IF_DESCR
import com.mussonindustrial.embr.snmp.testing.IF_SPEED
import com.mussonindustrial.embr.snmp.testing.MutableClock
import com.mussonindustrial.embr.snmp.testing.OPEN_PDU_SIZE
import com.mussonindustrial.embr.snmp.testing.SYSTEM
import com.mussonindustrial.embr.snmp.testing.client
import com.mussonindustrial.embr.snmp.testing.startingProfile
import com.mussonindustrial.embr.snmp.testing.withInterfaceTable
import com.mussonindustrial.embr.snmp.testing.withPortDescriptions
import com.mussonindustrial.embr.snmp.testing.withSystemGroup
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainOnly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit
import org.snmp4j.PDU
import org.snmp4j.smi.OID

class SnmpReaderTest :
    DescribeSpec(
        {
            fun SnmpResult.text(): String? =
                ((this as? SnmpResult.Value)?.value as? SnmpValue.OctetString)?.text

            describe("SnmpReader") {
                it("splits requests the agent answers with tooBig until every value is read") {
                    val agent = FakeAgent()
                    agent.maxResponseSize = 1024
                    val oids = agent.withPortDescriptions(48).map { Oid.parse(it) }
                    val client = agent.client()

                    val results = client.reader.get(oids).get(10, TimeUnit.SECONDS)

                    results shouldHaveSize 48
                    results.forEach {
                        it.value
                            .shouldBeInstanceOf<SnmpResult.Value>()
                            .value
                            .shouldBeInstanceOf<SnmpValue.OctetString>()
                    }
                    client.profile.maxResponsePduSize shouldBeLessThan OPEN_PDU_SIZE
                }

                it("splits requests the agent leaves unanswered until every value is read") {
                    val agent = FakeAgent()
                    agent.maxResponseSize = 1024
                    agent.answersOversizedWithTooBig = false
                    val oids = agent.withPortDescriptions(8).map { Oid.parse(it) }
                    val client = agent.client()

                    val results = client.reader.get(oids).get(30, TimeUnit.SECONDS)

                    results.forEach {
                        it.value
                            .shouldBeInstanceOf<SnmpResult.Value>()
                            .value
                            .shouldBeInstanceOf<SnmpValue.OctetString>()
                    }
                    client.connection.isAdmittingRequests shouldBe true
                }

                it("reports every OID as unanswered when the agent is unreachable") {
                    val agent = FakeAgent()
                    val oids = agent.withPortDescriptions(3).map { Oid.parse(it) }
                    agent.isReachable = false

                    val results = agent.client().reader.get(oids).get(10, TimeUnit.SECONDS)

                    results.map { it.value } shouldContainOnly listOf(SnmpResult.NoResponse)
                }

                it("learns that an agent answers one OID per request") {
                    val agent = FakeAgent()
                    agent.maxBindingsAnswered = 1
                    val oids = agent.withPortDescriptions(6, length = 10).map { Oid.parse(it) }
                    val client = agent.client()
                    val reader = client.reader

                    val first = reader.get(oids).get(10, TimeUnit.SECONDS)
                    val sentBefore = agent.requests.size
                    val second = reader.get(oids).get(10, TimeUnit.SECONDS)

                    (first + second).forEach { it.value.shouldBeInstanceOf<SnmpResult.Value>() }
                    client.profile.maxBindingsPerRequest shouldBe 1
                    val portOids = oids.map { it.numeric }.toSet()
                    agent.requests
                        .drop(sentBefore)
                        .filter { request ->
                            request.variableBindings.all { it.oid.toDottedString() in portOids }
                        }
                        .map { it.size() }
                        .toSet() shouldBe setOf(1)
                    client.connection.isAdmittingRequests shouldBe true
                }

                it(
                    "tries the first and last OIDs alone and keeps its limits when the agent is unreachable",
                ) {
                    val agent = FakeAgent()
                    val oids = agent.withPortDescriptions(6, length = 10).map { Oid.parse(it) }
                    agent.isReachable = false
                    val client = agent.client()

                    client.reader.get(oids).get(10, TimeUnit.SECONDS)

                    agent.requests.map { it.size() } shouldBe listOf(6, 1, 1)
                    client.profile.maxBindingsPerRequest shouldBe
                        SnmpAgentProfile.UNLIMITED_BINDINGS
                }

                it("quarantines an OID that is never answered and reads the others") {
                    val agent = FakeAgent()
                    agent.timeout = Duration.ofMillis(100)
                    val oids = agent.withPortDescriptions(6, length = 10).map { Oid.parse(it) }
                    val poison = oids[2]
                    agent.unansweredOids += OID(poison.numeric)
                    val client = agent.client()
                    val reader = client.reader

                    val first = reader.get(oids).get(10, TimeUnit.SECONDS)
                    val sentBefore = agent.requests.size
                    val second = reader.get(oids).get(10, TimeUnit.SECONDS)

                    listOf(first, second).forEach { results ->
                        results.single { it.oid == poison }.value shouldBe SnmpResult.NoResponse
                        results
                            .filter { it.oid != poison }
                            .forEach {
                                it.value.shouldBeInstanceOf<SnmpResult.Value>()
                            }
                    }
                    client.quarantine.isQuarantined(poison) shouldBe true
                    client.profile.maxBindingsPerRequest shouldBe
                        SnmpAgentProfile.UNLIMITED_BINDINGS
                    agent.requests.drop(sentBefore).map { it.size() } shouldBe listOf(5)
                }

                it("quarantines an OID that fails the whole request and reads the others") {
                    val agent = FakeAgent()
                    val oids = agent.withPortDescriptions(6, length = 10).map { Oid.parse(it) }
                    val culprit = oids[3]
                    agent.failingOids += OID(culprit.numeric)
                    val client = agent.client()

                    val results = client.reader.get(oids).get(10, TimeUnit.SECONDS)

                    results.single { it.oid == culprit }.value shouldBe
                        SnmpResult.AgentError(SnmpError.GEN_ERR)
                    results
                        .filter { it.oid != culprit }
                        .forEach {
                            it.value.shouldBeInstanceOf<SnmpResult.Value>()
                        }
                    client.quarantine.isQuarantined(culprit) shouldBe true
                }

                it("retries a quarantined OID alone and releases it once it answers") {
                    val clock = MutableClock(Instant.now())
                    val agent = FakeAgent()
                    agent.timeout = Duration.ofMillis(100)
                    val oids = agent.withPortDescriptions(4, length = 10).map { Oid.parse(it) }
                    val poison = oids.first()
                    agent.unansweredOids += OID(poison.numeric)
                    val client = agent.client(clock = clock)
                    val reader = client.reader
                    reader.get(oids).get(10, TimeUnit.SECONDS)

                    agent.unansweredOids.clear()
                    clock.advance(OidQuarantine.FAILED_OID_BACKOFF.initial)
                    val sentBefore = agent.requests.size
                    val results = reader.get(oids).get(10, TimeUnit.SECONDS)

                    results.forEach { it.value.shouldBeInstanceOf<SnmpResult.Value>() }
                    agent.requests.drop(sentBefore).last().variableBindings.map {
                        it.oid.toDottedString()
                    } shouldBe listOf(poison.numeric)
                    client.quarantine.isQuarantined(poison) shouldBe false
                }

                it("quarantines nothing when the agent stops answering") {
                    val agent = FakeAgent()
                    val oids = agent.withPortDescriptions(6, length = 10).map { Oid.parse(it) }
                    agent.isReachable = false
                    val client = agent.client()

                    client.reader.get(oids).get(10, TimeUnit.SECONDS)

                    client.quarantine.size shouldBe 0
                }

                it("reads each row of a table with its own value when the agent merges rows") {
                    val agent = FakeAgent().withSystemGroup().withInterfaceTable(rows = 3)
                    agent.mergesTableRows = true
                    val descriptions = (1..3).map { Oid.parse("$IF_DESCR.$it") }
                    val speeds = (1..3).map { Oid.parse("$IF_SPEED.$it") }
                    val sysName = Oid.parse("$SYSTEM.5.0")
                    val client = agent.client()

                    val results =
                        client.reader.get(descriptions + speeds + sysName).get(10, TimeUnit.SECONDS)

                    results.filter { it.oid in descriptions }.map { it.value.text() } shouldBe
                        listOf("port 1", "port 2", "port 3")
                    agent.requests.map { it.type } shouldContain PDU.GETBULK
                    agent.requests
                        .filter { it.type == PDU.GET }
                        .forEach { request ->
                            request.variableBindings
                                .map { it.oid.toString() }
                                .count {
                                    it.startsWith("$IF_DESCR.") || it.startsWith("$IF_SPEED.")
                                } shouldBeLessThanOrEqual 1
                        }
                }

                it("reads each row with its own value before GETBULK support is known") {
                    val agent = FakeAgent().withSystemGroup().withInterfaceTable(rows = 3)
                    agent.mergesTableRows = true
                    val descriptions = (1..3).map { Oid.parse("$IF_DESCR.$it") }
                    val speeds = (1..3).map { Oid.parse("$IF_SPEED.$it") }
                    val client = agent.client(profile = agent.startingProfile())

                    val results = client.reader.get(descriptions + speeds).get(10, TimeUnit.SECONDS)

                    results.filter { it.oid in descriptions }.map { it.value.text() } shouldBe
                        listOf("port 1", "port 2", "port 3")
                    agent.requests.map { it.type } shouldNotContain PDU.GETBULK
                    agent.requests.forEach { request ->
                        request.variableBindings
                            .map { it.oid.toString() }
                            .count { it.startsWith("$IF_DESCR.") } shouldBeLessThanOrEqual 1
                    }
                }

                it("reads the rest of a table and holds back a missing row") {
                    val agent = FakeAgent().withInterfaceTable(rows = 3)
                    agent.mergesTableRows = true
                    val present = (1..3).map { Oid.parse("$IF_DESCR.$it") }
                    val missing = Oid.parse("$IF_DESCR.4")
                    val client = agent.client()
                    val reader = client.reader

                    val first = reader.get(present + missing).get(10, TimeUnit.SECONDS)
                    val sentBefore = agent.requests.size
                    val second = reader.get(present + missing).get(10, TimeUnit.SECONDS)

                    listOf(first, second).forEach { results ->
                        results.filter { it.oid in present }.map { it.value.text() } shouldBe
                            listOf("port 1", "port 2", "port 3")
                        results.single { it.oid == missing }.value shouldBe SnmpResult.NotFound
                    }
                    client.quarantine.isQuarantined(missing) shouldBe true
                    agent.requests
                        .drop(sentBefore)
                        .flatMap { it.variableBindings }
                        .map { it.oid.toString() } shouldNotContain missing.numeric
                }

                FakeAgentResponder.GetBulkAnomaly.entries.forEach { anomaly ->
                    it("reads the rest of a table with GETs when GETBULK $anomaly") {
                        val agent = FakeAgent().withInterfaceTable(rows = 3)
                        agent.getBulkAnomaly = anomaly
                        val descriptions = (1..3).map { Oid.parse("$IF_DESCR.$it") }
                        val client = agent.client()

                        val results = client.reader.get(descriptions).get(10, TimeUnit.SECONDS)

                        results.map { it.value.text() } shouldBe
                            listOf("port 1", "port 2", "port 3")
                        client.quarantine.size shouldBe 0
                        agent.requests
                            .filter { it.type == PDU.GET }
                            .forEach { it.size() shouldBe 1 }
                    }
                }

                it("reads a table with GETs when GETBULK goes unanswered") {
                    val agent = FakeAgent().withInterfaceTable(rows = 3)
                    agent.getBulkRefusal = FakeAgentResponder.GetBulkRefusal.IGNORED
                    val descriptions = (1..3).map { Oid.parse("$IF_DESCR.$it") }
                    val client = agent.client()

                    val results = client.reader.get(descriptions).get(10, TimeUnit.SECONDS)

                    results.map { it.value.text() } shouldBe listOf("port 1", "port 2", "port 3")
                    agent.requests.map { it.type } shouldContain PDU.GET
                }

                it("reads a table with GETs before GETBULK is known") {
                    val agent = FakeAgent().withInterfaceTable(rows = 3)
                    val descriptions = (1..3).map { Oid.parse("$IF_DESCR.$it") }
                    val client = agent.client(profile = agent.startingProfile())

                    client.reader.get(descriptions).get(10, TimeUnit.SECONDS)

                    agent.requests.map { it.type }.toSet() shouldBe setOf(PDU.GET)
                }

                it("asks for a missing OID alone once, then holds it back") {
                    val agent = FakeAgent().withInterfaceTable(rows = 3)
                    val oids = (1..3).map { Oid.parse("$IF_DESCR.$it") } + Oid.parse("$IF_DESCR.9")
                    val client = agent.client(profile = agent.startingProfile())
                    val reader = client.reader

                    reader.get(oids).get(10, TimeUnit.SECONDS)
                    val sentBefore = agent.requests.size
                    reader.get(oids).get(10, TimeUnit.SECONDS)

                    agent.requests
                        .drop(sentBefore)
                        .flatMap { it.variableBindings }
                        .map { it.oid.toString() } shouldNotContain "$IF_DESCR.9"
                    client.quarantine.isQuarantined(Oid.parse("$IF_DESCR.9")) shouldBe true
                }

                it("reads a held back OID again once the agent has it") {
                    val clock = MutableClock(Instant.now())
                    val agent = FakeAgent().withInterfaceTable(rows = 3)
                    val added = Oid.parse("$IF_DESCR.4")
                    val oids = (1..3).map { Oid.parse("$IF_DESCR.$it") } + added
                    val client = agent.client(clock = clock)
                    val reader = client.reader
                    reader.get(oids).get(10, TimeUnit.SECONDS)

                    agent.withInterfaceTable(rows = 4)
                    clock.advance(OidQuarantine.MISSING_OID_BACKOFF.initial)
                    val results = reader.get(oids).get(10, TimeUnit.SECONDS)

                    results.single { it.oid == added }.value.shouldBeInstanceOf<SnmpResult.Value>()
                    client.quarantine.isQuarantined(added) shouldBe false
                }

                it("holds back nothing when a single OID goes unanswered") {
                    val agent = FakeAgent()
                    val oid = Oid.parse(agent.withPortDescriptions(1).single())
                    agent.isReachable = false
                    val client = agent.client()

                    client.reader.get(listOf(oid)).get(10, TimeUnit.SECONDS)

                    client.quarantine.size shouldBe 0
                }

                it("merges reads from separate callers that wait at the same time") {
                    val agent = FakeAgent()
                    agent.responseDelay = Duration.ofMillis(30)
                    val oids = agent.withPortDescriptions(4, length = 10).map { Oid.parse(it) }
                    val client =
                        agent.client(
                            tuning = FAST_TUNING.copy(maxInFlight = 1),
                        )
                    val reader = client.reader

                    val reads = oids.map { reader.get(listOf(it)) }

                    reads.forEach {
                        it.get(10, TimeUnit.SECONDS)
                            .single()
                            .value
                            .shouldBeInstanceOf<SnmpResult.Value>()
                    }
                    agent.requests.size shouldBe 2
                }

                it("never merges reads of different rows of one table") {
                    val agent = FakeAgent().withInterfaceTable(rows = 3)
                    agent.mergesTableRows = true
                    agent.responseDelay = Duration.ofMillis(30)
                    val client =
                        agent.client(
                            tuning = FAST_TUNING.copy(maxInFlight = 1),
                        )
                    val reader = client.reader

                    val reads = (1..3).map { reader.get(listOf(Oid.parse("$IF_DESCR.$it"))) }

                    reads.map { it.get(10, TimeUnit.SECONDS).single().value.text() } shouldBe
                        listOf("port 1", "port 2", "port 3")
                }

                it("never merges reads of different rows of one table before discovery") {
                    val agent = FakeAgent().withInterfaceTable(rows = 3)
                    agent.mergesTableRows = true
                    agent.responseDelay = Duration.ofMillis(30)
                    val client =
                        agent.client(
                            profile = agent.startingProfile(),
                            tuning = FAST_TUNING.copy(maxInFlight = 1),
                        )

                    val reads = (1..3).map { client.reader.get(listOf(Oid.parse("$IF_DESCR.$it"))) }

                    reads.map { it.get(10, TimeUnit.SECONDS).single().value.text() } shouldBe
                        listOf("port 1", "port 2", "port 3")
                }

                it("keeps requests within the starting size before discovery") {
                    val agent = FakeAgent()
                    val oids = agent.withPortDescriptions(20, length = 10).map { Oid.parse(it) }
                    val client = agent.client(profile = agent.startingProfile())

                    client.reader.get(oids).get(10, TimeUnit.SECONDS)

                    agent.requests.forEach {
                        it.berLength shouldBeLessThanOrEqual SnmpAgentProfile.STARTING_PDU_SIZE
                    }
                }

                it("requests a repeated OID once") {
                    val agent = FakeAgent()
                    val oid = Oid.parse(agent.withPortDescriptions(1).single())

                    agent.client().reader.get(listOf(oid, oid)).get(10, TimeUnit.SECONDS)

                    agent.requestedOids() shouldHaveSize 1
                }
            }
        },
    )
