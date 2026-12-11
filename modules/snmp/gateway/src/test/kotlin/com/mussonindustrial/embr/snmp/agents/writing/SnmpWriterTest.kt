package com.mussonindustrial.embr.snmp.agents.writing

import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ValuesRead
import com.mussonindustrial.embr.snmp.agents.values.SnmpDataType
import com.mussonindustrial.embr.snmp.agents.values.SnmpError
import com.mussonindustrial.embr.snmp.agents.values.SnmpWriteResult
import com.mussonindustrial.embr.snmp.model.BasicOidValue
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.testing.FakeAgent
import com.mussonindustrial.embr.snmp.testing.client
import com.mussonindustrial.embr.snmp.util.toResult
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.util.concurrent.TimeUnit
import org.snmp4j.PDU
import org.snmp4j.smi.Gauge32
import org.snmp4j.smi.Integer32
import org.snmp4j.smi.OID
import org.snmp4j.smi.OctetString

class SnmpWriterTest :
    DescribeSpec(
        {
            val writableInteger = "1.3.6.1.4.1.8072.9999.9999.2.1.0"
            val writableString = "1.3.6.1.4.1.8072.9999.9999.2.2.0"
            val readOnly = "1.3.6.1.4.1.8072.9999.9999.1.1.0"

            fun agent() =
                FakeAgent().apply {
                    mib[OID(writableInteger)] = Integer32(0)
                    mib[OID(writableString)] = OctetString("writable")
                    mib[OID(readOnly)] = Integer32(-42)
                    writable += listOf(OID(writableInteger), OID(writableString))
                }

            fun FakeAgent.write(vararg writes: Pair<String, Any?>): List<SnmpWriteResult> {
                val client = client()
                return client
                    .write(writes.map { (oid, value) -> Oid.parse(oid) to value })
                    .get(10, TimeUnit.SECONDS)
                    .map { it.value }
            }

            fun FakeAgent.setRequests() = requests.filter { it.type == PDU.SET }

            describe("SnmpWriter") {
                it("sends every value of one write in a single SET") {
                    val agent = agent()

                    val statuses = agent.write(writableInteger to 7, writableString to "hello")

                    statuses shouldContainExactly
                        listOf(SnmpWriteResult.Written, SnmpWriteResult.Written)
                    agent.setRequests().size shouldBe 1
                    agent.mib[OID(writableInteger)] shouldBe Integer32(7)
                    agent.mib[OID(writableString)] shouldBe OctetString("hello")
                }

                it("re-sends the other values when the agent rejects one before applying") {
                    val agent = agent()

                    val statuses = agent.write(readOnly to 1, writableInteger to 7)

                    statuses shouldContainExactly
                        listOf(
                            SnmpWriteResult.Rejected(SnmpError.NOT_WRITABLE),
                            SnmpWriteResult.Written,
                        )
                    agent.mib[OID(writableInteger)] shouldBe Integer32(7)
                    agent.mib[OID(readOnly)] shouldBe Integer32(-42)
                }

                it("does not re-send after a failure that may have applied values") {
                    val agent = agent()
                    agent.nextSetErrorStatus = PDU.commitFailed

                    val statuses = agent.write(writableInteger to 7, writableString to "hello")

                    statuses shouldContainExactly
                        listOf(
                            SnmpWriteResult.Rejected(SnmpError.COMMIT_FAILED),
                            SnmpWriteResult.Rejected(SnmpError.COMMIT_FAILED),
                        )
                    agent.setRequests().size shouldBe 1
                }

                it("types a new table row from its siblings") {
                    val agent = agent()
                    val newRow = "1.3.6.1.4.1.8072.9999.9999.4.1.3"
                    agent.writable += OID(newRow)
                    val client = agent.client()
                    listOf("1.3.6.1.4.1.8072.9999.9999.4.1.1", "1.3.6.1.4.1.8072.9999.9999.4.1.2")
                        .forEach {
                            client.publish(
                                ValuesRead(
                                    listOf(BasicOidValue(Oid.parse(it), Gauge32(5).toResult())),
                                ),
                            )
                        }

                    client.write(listOf(Oid.parse(newRow) to 9)).get(10, TimeUnit.SECONDS)

                    agent.mib[OID(newRow)] shouldBe Gauge32(9)
                }

                it("reports values that cannot be converted without sending them") {
                    val agent = agent()

                    val statuses = agent.write(writableInteger to "not a number")

                    statuses shouldContainExactly
                        listOf(SnmpWriteResult.InvalidValue(SnmpDataType.INT32))
                    agent.setRequests().size shouldBe 0
                }
            }
        },
    )
