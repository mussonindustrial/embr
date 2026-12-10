package com.mussonindustrial.embr.snmp.model

import com.mussonindustrial.embr.snmp.util.toOid
import com.mussonindustrial.embr.snmp.util.toSnmp4j
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.snmp4j.smi.OID

class NumericOidTest :
    DescribeSpec(
        {
            describe("NumericOid") {
                it("parses dotted numbers with an optional leading dot") {
                    Oid.parse("1.3.6.1").numeric shouldBe "1.3.6.1"
                    Oid.parse(" .1.3.6.1 ").numeric shouldBe "1.3.6.1"
                }

                it("parses the empty string as the root") {
                    Oid.parse("").numeric shouldBe ""
                }

                it("keeps arcs up to the largest unsigned 32-bit value") {
                    Oid.parse("1.4294967295").numeric shouldBe "1.4294967295"
                }

                it("rejects text that is not a numeric OID") {
                    listOf("1.4294967296", "1..3", "1.3.", "abc", "1.-3").forEach {
                        shouldThrow<IllegalArgumentException> { Oid.parse(it) }
                    }
                }

                it("knows its parent and index") {
                    val oid = Oid.parse("1.3.6.1.2")
                    oid.parent.numeric shouldBe "1.3.6.1"
                    oid.index shouldBe 2
                }

                it("is equal to another OID with the same arcs and suffix") {
                    Oid.parse("1.3.6") shouldBe Oid.parse("1.3.6")
                    "1.3.6/DataType".asExtendedOid() shouldBe "1.3.6/DataType".asExtendedOid()
                    "1.3.6/DataType".asExtendedOid() shouldNotBe "1.3.6".asExtendedOid()
                }

                it("converts to and from snmp4j without losing large arcs") {
                    val oid = Oid.parse("1.3.4294967295")
                    oid.toSnmp4j() shouldBe OID("1.3.4294967295")
                    oid.toSnmp4j().toOid() shouldBe oid
                }
            }
        },
    )
