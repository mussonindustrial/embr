package com.mussonindustrial.embr.snmp.util

import com.mussonindustrial.embr.snmp.agents.values.SnmpDataType
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.agents.values.SnmpValue
import com.mussonindustrial.embr.snmp.model.Oid
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import org.snmp4j.smi.Counter32
import org.snmp4j.smi.Counter64
import org.snmp4j.smi.Gauge32
import org.snmp4j.smi.Integer32
import org.snmp4j.smi.IpAddress
import org.snmp4j.smi.Null
import org.snmp4j.smi.OID
import org.snmp4j.smi.OctetString
import org.snmp4j.smi.TimeTicks
import org.snmp4j.smi.UnsignedInteger32
import org.snmp4j.smi.Variable

class Snmp4jValuesTest :
    DescribeSpec(
        {
            val samples: List<Pair<Variable, SnmpValue>> =
                listOf(
                    Integer32(-42) to SnmpValue.Integer32(-42),
                    UnsignedInteger32(4294967295L) to
                        SnmpValue.Unsigned32(SnmpDataType.UINT32, 4294967295L),
                    Counter32(4000000000L) to
                        SnmpValue.Unsigned32(SnmpDataType.COUNTER32, 4000000000L),
                    Gauge32(5) to SnmpValue.Unsigned32(SnmpDataType.GAUGE32, 5),
                    TimeTicks(3000000000L) to
                        SnmpValue.Unsigned32(SnmpDataType.TIME_TICKS, 3000000000L),
                    Counter64(-1L) to SnmpValue.Counter64(ULong.MAX_VALUE),
                    OctetString("switch") to SnmpValue.OctetString("switch".toByteArray()),
                    OID("1.3.6.1.4.1.248") to
                        SnmpValue.ObjectIdentifier(Oid.parse("1.3.6.1.4.1.248")),
                    IpAddress("10.17.130.42") to SnmpValue.IpAddress("10.17.130.42"),
                    Null() to SnmpValue.Null,
                )

            describe("snmp4j value conversion") {
                it("converts each snmp4j value to our value and back") {
                    samples.forEach { (variable, value) ->
                        variable.toSnmpValue() shouldBe value
                        value.toVariable() shouldBe variable
                    }
                }

                it("reports exception values as not found") {
                    listOf(Null.noSuchObject, Null.noSuchInstance, Null.endOfMibView).forEach {
                        it.toResult() shouldBe SnmpResult.NotFound
                    }
                }

                it("keeps the encoded size of a value") {
                    val result = OctetString("switch").toResult() as SnmpResult.Value
                    result.encodedSize shouldBe OctetString("switch").berLength
                }

                it("shows octet strings as text or hex, as snmp4j does") {
                    val samples =
                        listOf(
                            "switch".toByteArray(),
                            byteArrayOf(0x00, 0x1a, 0xff.toByte()),
                            "line\r\nnext\t".toByteArray(),
                            "café".toByteArray(),
                        )
                    samples.forEach { bytes ->
                        SnmpValue.OctetString(bytes).text shouldBe OctetString(bytes).toString()
                    }
                }
            }

            describe("SnmpDataType") {
                it("reads written values as the data type") {
                    SnmpDataType.GAUGE32.valueOf("4000000000") shouldBe
                        SnmpValue.Unsigned32(SnmpDataType.GAUGE32, 4000000000L)
                    SnmpDataType.OBJECT_IDENTIFIER.valueOf(".1.3.6") shouldBe
                        SnmpValue.ObjectIdentifier(Oid.parse("1.3.6"))
                    SnmpDataType.IP_ADDRESS.valueOf("10.017.1.2") shouldBe
                        SnmpValue.IpAddress("10.17.1.2")
                }

                it("rejects an IP address that is not IPv4") {
                    shouldThrow<IllegalArgumentException> {
                        SnmpDataType.IP_ADDRESS.valueOf("router.local")
                    }
                }
            }
        },
    )
