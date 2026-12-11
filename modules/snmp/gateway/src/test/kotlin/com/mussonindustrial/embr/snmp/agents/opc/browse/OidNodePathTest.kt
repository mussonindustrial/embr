package com.mussonindustrial.embr.snmp.agents.opc.browse

import com.mussonindustrial.embr.snmp.mibs.EXAMPLE_MIB
import com.mussonindustrial.embr.snmp.mibs.MibIndex
import com.mussonindustrial.embr.snmp.mibs.mibIndexOf
import com.mussonindustrial.embr.snmp.model.Oid
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

class OidNodePathTest :
    DescribeSpec(
        {
            val mibs = mibIndexOf("example.mib" to EXAMPLE_MIB)
            val portState3 = Oid.parse("1.3.6.1.4.1.99999.1.3.1.2.3")

            describe("OidNodePath") {
                it("reads an OID node path") {
                    OidNodePath.parse("1.3.6.1", MibIndex.EMPTY) shouldBe
                        OidNodePath(Oid.parse("1.3.6.1"), null)
                }

                it("reads an OID property path") {
                    val path = OidNodePath.parse("1.3.6.1/DataType", MibIndex.EMPTY)
                    path shouldBe OidNodePath(Oid.parse("1.3.6.1"), "DataType")
                    path?.toIdentifier(MibIndex.EMPTY) shouldBe "1.3.6.1/DataType"
                }

                it("reads qualified and unqualified symbolic paths") {
                    OidNodePath.parse("EXAMPLE-MIB::portState.3", mibs) shouldBe
                        OidNodePath(portState3, null, OidNaming.SYMBOLIC)
                    OidNodePath.parse("portState.3/DataType", mibs) shouldBe
                        OidNodePath(portState3, "DataType", OidNaming.SYMBOLIC)
                }

                it("names symbolic paths by module") {
                    OidNodePath(portState3, "DataType", OidNaming.SYMBOLIC)
                        .toIdentifier(mibs) shouldBe "EXAMPLE-MIB::portState.3/DataType"
                }

                it("claims symbolic paths it cannot resolve yet") {
                    OidNodePath.isOidPath("OTHER-MIB::thing.1") shouldBe true
                    OidNodePath.isOidPath("thing.1") shouldBe true
                    OidNodePath.parse("thing.1", mibs).shouldBeNull()
                    OidNodePath.unresolvedReason("thing.1", mibs) shouldContain "thing"
                }

                it("explains an ambiguous name") {
                    val clash =
                        """
                        CLASH-MIB DEFINITIONS ::= BEGIN
                        IMPORTS enterprises FROM SNMPv2-SMI;
                        portState OBJECT IDENTIFIER ::= { enterprises 77777 }
                        END
                        """
                    val clashing = mibIndexOf("example.mib" to EXAMPLE_MIB, "clash.mib" to clash)

                    OidNodePath.parse("portState.3", clashing).shouldBeNull()
                    OidNodePath.unresolvedReason("portState.3", clashing) shouldContain
                        "CLASH-MIB::portState"
                }

                it("leaves other device nodes alone") {
                    OidNodePath.isOidPath("Diagnostics/Status") shouldBe false
                    OidNodePath.isOidPath("Numeric") shouldBe false
                    OidNodePath.isOidPath("Symbolic") shouldBe false
                    OidNodePath.isOidPath("ReadTable") shouldBe false
                    OidNodePath.isOidPath("") shouldBe false
                }
            }
        },
    )
