package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.agents.client.SnmpAgentProfile
import com.mussonindustrial.embr.snmp.agents.objects.SnmpResult
import com.mussonindustrial.embr.snmp.model.Snmp4jOid
import com.mussonindustrial.embr.snmp.testing.FakeAgent
import com.mussonindustrial.embr.snmp.testing.client
import com.mussonindustrial.embr.snmp.testing.withPortDescriptions
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainOnly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.util.concurrent.TimeUnit
import org.snmp4j.smi.OctetString

class SnmpReaderTest :
    DescribeSpec(
        {
            describe("SnmpReader") {
                it("splits requests the agent answers with tooBig until every value is read") {
                    val agent = FakeAgent()
                    agent.maxResponseSize = 1024
                    val oids = agent.withPortDescriptions(48).map { Snmp4jOid(it) }
                    val client = agent.client()

                    val results = SnmpReader(client).get(oids).get(10, TimeUnit.SECONDS)

                    results shouldHaveSize 48
                    results.forEach {
                        it.value
                            .shouldBeInstanceOf<SnmpResult.Value>()
                            .variable
                            .shouldBeInstanceOf<OctetString>()
                    }
                    client.profile.maxResponsePduSize shouldBeLessThan
                        SnmpAgentProfile.DEFAULT_MAX_PDU_SIZE
                }

                it("splits requests the agent leaves unanswered until every value is read") {
                    val agent = FakeAgent()
                    agent.maxResponseSize = 1024
                    agent.answersOversizedWithTooBig = false
                    val oids = agent.withPortDescriptions(8).map { Snmp4jOid(it) }
                    val client = agent.client()

                    val results = SnmpReader(client).get(oids).get(30, TimeUnit.SECONDS)

                    results.forEach {
                        it.value
                            .shouldBeInstanceOf<SnmpResult.Value>()
                            .variable
                            .shouldBeInstanceOf<OctetString>()
                    }
                    client.connection.isAdmittingRequests shouldBe true
                }

                it("reports every OID as unanswered when the agent is unreachable") {
                    val agent = FakeAgent()
                    val oids = agent.withPortDescriptions(3).map { Snmp4jOid(it) }
                    agent.isReachable = false

                    val results = SnmpReader(agent.client()).get(oids).get(10, TimeUnit.SECONDS)

                    results.map { it.value } shouldContainOnly listOf(SnmpResult.NoResponse)
                }

                it("requests a repeated OID once") {
                    val agent = FakeAgent()
                    val oid = Snmp4jOid(agent.withPortDescriptions(1).single())

                    SnmpReader(agent.client()).get(listOf(oid, oid)).get(10, TimeUnit.SECONDS)

                    agent.requestedOids() shouldHaveSize 1
                }
            }
        },
    )
