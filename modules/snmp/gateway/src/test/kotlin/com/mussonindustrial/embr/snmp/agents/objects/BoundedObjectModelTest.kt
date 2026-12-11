package com.mussonindustrial.embr.snmp.agents.objects

import com.mussonindustrial.embr.snmp.agents.events.SnmpAgentEvent.ValuesRead
import com.mussonindustrial.embr.snmp.agents.values.SnmpDataType
import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.model.BasicOidValue
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.testing.handle
import com.mussonindustrial.embr.snmp.util.toResult
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.snmp4j.smi.Gauge32
import org.snmp4j.smi.Integer32
import org.snmp4j.smi.Null
import org.snmp4j.smi.OctetString
import org.snmp4j.smi.Variable

class BoundedObjectModelTest :
    DescribeSpec(
        {
            fun BoundedObjectModel.readValue(oid: String, variable: Variable) =
                handle(ValuesRead(listOf(BasicOidValue(Oid.parse(oid), variable.toResult()))))

            describe("BoundedObjectModel") {
                it("learns the data type and size of observed values") {
                    val model = BoundedObjectModel()

                    model.readValue("1.3.6.1.2.1.1.5.0", OctetString("switch"))

                    model.describe(Oid.parse("1.3.6.1.2.1.1.5.0")) shouldBe
                        ObjectModel.Descriptor(
                            SnmpDataType.OCTET_STRING,
                            OctetString("switch").berLength,
                        )
                }

                it("ignores exceptions and failures") {
                    val model = BoundedObjectModel()

                    model.readValue("1.3.6.1.2.1.1.5.0", Null.noSuchInstance)
                    model.handle(
                        ValuesRead(
                            listOf(
                                BasicOidValue(
                                    Oid.parse("1.3.6.1.2.1.1.6.0"),
                                    SnmpResult.NoResponse,
                                ),
                            ),
                        ),
                    )

                    model.size shouldBe 0
                }

                it("keeps the largest size observed while the type is unchanged") {
                    val model = BoundedObjectModel()
                    val long = OctetString("x".repeat(100))

                    model.readValue("1.3.6.1.2.1.1.5.0", long)
                    model.readValue("1.3.6.1.2.1.1.5.0", OctetString("x"))

                    model.describe(Oid.parse("1.3.6.1.2.1.1.5.0"))?.expectedSize shouldBe
                        long.berLength
                }

                it("replaces the type when the agent reports a different one") {
                    val model = BoundedObjectModel()

                    model.readValue("1.3.6.1.2.1.1.5.0", OctetString("x"))
                    model.readValue("1.3.6.1.2.1.1.5.0", Integer32(1))

                    model.describe(Oid.parse("1.3.6.1.2.1.1.5.0"))?.dataType shouldBe
                        SnmpDataType.INT32
                }

                it("forgets the least recently used OIDs beyond its capacity") {
                    val model = BoundedObjectModel(capacity = 2)

                    model.readValue("1.3.6.1.1.0", Integer32(1))
                    model.readValue("1.3.6.1.2.0", Integer32(1))
                    model.readValue("1.3.6.1.3.0", Integer32(1))

                    model.describe(Oid.parse("1.3.6.1.1.0")).shouldBeNull()
                    model.size shouldBe 2
                }

                it("never forgets pinned OIDs") {
                    val model = BoundedObjectModel(capacity = 1)
                    model.pin(listOf(Oid.parse("1.3.6.1.1.0")))

                    model.readValue("1.3.6.1.1.0", Integer32(1))
                    model.readValue("1.3.6.1.2.0", Integer32(1))
                    model.readValue("1.3.6.1.3.0", Integer32(1))

                    model.describe(Oid.parse("1.3.6.1.1.0")).shouldNotBeNull()
                    model.size shouldBe 2
                }

                it("reports the data type shared by every known sibling") {
                    val model = BoundedObjectModel()
                    model.readValue("1.3.6.1.2.1.2.2.1.5.1", Gauge32(1000))
                    model.readValue("1.3.6.1.2.1.2.2.1.5.2", Gauge32(1000))

                    model.siblingDataType(Oid.parse("1.3.6.1.2.1.2.2.1.5.3")) shouldBe
                        SnmpDataType.GAUGE32
                }

                it("reports no sibling data type when siblings disagree") {
                    val model = BoundedObjectModel()
                    model.readValue("1.3.6.1.2.1.1.1.0", OctetString("x"))
                    model.readValue("1.3.6.1.2.1.1.3.0", Gauge32(1))

                    model.siblingDataType(Oid.parse("1.3.6.1.2.1.1.9.0")).shouldBeNull()
                }
            }
        },
    )
