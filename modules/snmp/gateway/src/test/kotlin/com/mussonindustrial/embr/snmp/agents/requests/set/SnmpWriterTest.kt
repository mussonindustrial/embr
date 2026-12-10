package com.mussonindustrial.embr.snmp.agents.requests.set

import com.mussonindustrial.embr.snmp.agents.objects.SnmpResult
import com.mussonindustrial.embr.snmp.agents.requests.get.SnmpReader
import com.mussonindustrial.embr.snmp.model.BasicOidValue
import com.mussonindustrial.embr.snmp.model.Snmp4jOid
import com.mussonindustrial.embr.snmp.testing.FakeAgent
import com.mussonindustrial.embr.snmp.testing.channel
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.util.concurrent.TimeUnit
import org.eclipse.milo.opcua.stack.core.StatusCodes
import org.eclipse.milo.opcua.stack.core.types.builtin.StatusCode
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

            fun FakeAgent.write(vararg writes: Pair<String, Any?>): List<StatusCode> {
                val channel = channel()
                val writer = SnmpWriter(channel, SnmpReader(channel))
                return writer
                    .set(writes.map { (oid, value) -> Snmp4jOid(oid) to value })
                    .get(10, TimeUnit.SECONDS)
                    .map { it.value }
            }

            fun FakeAgent.setRequests() = requests.filter { it.type == PDU.SET }

            describe("SnmpWriter") {
                it("sends every value of one write in a single SET") {
                    val agent = agent()

                    val statuses = agent.write(writableInteger to 7, writableString to "hello")

                    statuses shouldContainExactly listOf(StatusCode.GOOD, StatusCode.GOOD)
                    agent.setRequests().size shouldBe 1
                    agent.mib[OID(writableInteger)] shouldBe Integer32(7)
                    agent.mib[OID(writableString)] shouldBe OctetString("hello")
                }

                it("re-sends the other values when the agent rejects one before applying") {
                    val agent = agent()

                    val statuses = agent.write(readOnly to 1, writableInteger to 7)

                    statuses shouldContainExactly
                        listOf(StatusCode(StatusCodes.Bad_NotWritable), StatusCode.GOOD)
                    agent.mib[OID(writableInteger)] shouldBe Integer32(7)
                    agent.mib[OID(readOnly)] shouldBe Integer32(-42)
                }

                it("does not re-send after a failure that may have applied values") {
                    val agent = agent()
                    agent.nextSetErrorStatus = PDU.commitFailed

                    val statuses = agent.write(writableInteger to 7, writableString to "hello")

                    statuses shouldContainExactly
                        listOf(
                            StatusCode(StatusCodes.Bad_InternalError),
                            StatusCode(StatusCodes.Bad_InternalError),
                        )
                    agent.setRequests().size shouldBe 1
                }

                it("types a new table row from its siblings") {
                    val agent = agent()
                    val newRow = "1.3.6.1.4.1.8072.9999.9999.4.1.3"
                    agent.writable += OID(newRow)
                    val channel = agent.channel()
                    listOf("1.3.6.1.4.1.8072.9999.9999.4.1.1", "1.3.6.1.4.1.8072.9999.9999.4.1.2")
                        .forEach {
                            channel.model.observe(
                                BasicOidValue(Snmp4jOid(it), SnmpResult.Value(Gauge32(5))),
                            )
                        }

                    SnmpWriter(channel, SnmpReader(channel))
                        .set(listOf(Snmp4jOid(newRow) to 9))
                        .get(10, TimeUnit.SECONDS)

                    agent.mib[OID(newRow)] shouldBe Gauge32(9)
                }

                it("reports values that cannot be converted without sending them") {
                    val agent = agent()

                    val statuses = agent.write(writableInteger to "not a number")

                    statuses shouldContainExactly listOf(StatusCode(StatusCodes.Bad_TypeMismatch))
                    agent.setRequests().size shouldBe 0
                }
            }
        },
    )
