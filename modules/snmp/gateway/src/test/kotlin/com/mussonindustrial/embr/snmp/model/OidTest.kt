package com.mussonindustrial.embr.snmp.model

import com.mussonindustrial.embr.snmp.util.toOid
import com.mussonindustrial.embr.snmp.util.toSnmp4j
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.snmp4j.smi.OID

class OidTest :
    DescribeSpec(
        {
            describe("Oid") {
                it("parses dotted numbers with an optional leading dot") {
                    Oid.parse("1.3.6.1").numeric shouldBe "1.3.6.1"
                    Oid.parse(" .1.3.6.1 ").numeric shouldBe "1.3.6.1"
                }

                it("parses the empty string as the root") {
                    Oid.parse("") shouldBe Oid.ROOT
                    Oid.ROOT.isRoot shouldBe true
                }

                it("keeps arcs up to the largest unsigned 32-bit value") {
                    Oid.parse("1.4294967295").numeric shouldBe "1.4294967295"
                }

                it("rejects text that is not a numeric OID") {
                    listOf("1.4294967296", "1..3", "1.3.", "abc", "1.-3").forEach {
                        shouldThrow<IllegalArgumentException> { Oid.parse(it) }
                        Oid.isOid(it) shouldBe false
                    }
                }

                it("keeps the dotted string accessors scripts already use") {
                    val oid = Oid.parse("1.3.6.1.2")
                    oid.dottedString shouldBe "1.3.6.1.2"
                    oid.toDottedString() shouldBe "1.3.6.1.2"
                    oid.parent.numeric shouldBe "1.3.6.1"
                    oid.index shouldBe 2
                }

                it("builds and compares OIDs by their arcs") {
                    val mib2 = Oid.parse("1.3.6.1.2.1")
                    val ifDescr = mib2.extendedBy(Oid.parse("2.2.1.2"))

                    ifDescr.startsWith(mib2) shouldBe true
                    ifDescr.arcsAfter(mib2) shouldBe Oid.parse("2.2.1.2")
                    mib2.child(1) shouldBe Oid.parse("1.3.6.1.2.1.1")
                    ifDescr.size shouldBe 10
                    ifDescr[9] shouldBe 2
                }

                it("orders arcs as unsigned numbers, as SNMP does") {
                    listOf(
                            Oid.parse("1.4294967295"),
                            Oid.parse("1.3.6"),
                            Oid.parse("1.3"),
                            Oid.parse("1.10"),
                        )
                        .sorted()
                        .map { it.numeric } shouldContainExactly
                        listOf("1.3", "1.3.6", "1.10", "1.4294967295")
                }

                it("converts to and from snmp4j without losing large arcs") {
                    val oid = Oid.parse("1.3.4294967295")
                    oid.toSnmp4j() shouldBe OID("1.3.4294967295")
                    oid.toSnmp4j().toOid() shouldBe oid
                }
            }
        },
    )
