package com.mussonindustrial.embr.snmp.mibs

import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.opc.types.SnmpDataType
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

class MibIndexTest :
    DescribeSpec(
        {
            val example = "1.3.6.1.4.1.99999"
            val index = mibIndexOf("example.mib" to EXAMPLE_MIB, "legacy.mib" to LEGACY_MIB)

            fun objectNamed(name: String): MibObject {
                val resolved = index.resolve(name) as MibIndex.Resolution.Resolved
                return index.objectAt(resolved.oid)!!
            }

            describe("MibIndex") {
                it("resolves OIDs through imports and parents") {
                    objectNamed("portState").oid shouldBe Oid.parse("$example.1.3.1.2")
                    objectNamed("legacyCount").oid shouldBe Oid.parse("1.3.6.1.4.1.88888.2")
                    objectNamed("portStateChanged").oid shouldBe Oid.parse("$example.2.0.1")
                }

                it("classifies tables, rows, columns and scalars") {
                    objectNamed("portTable").kind shouldBe MibObject.Kind.TABLE
                    objectNamed("portEntry").kind shouldBe MibObject.Kind.ROW
                    objectNamed("portEntry").index shouldBe listOf("portIndex")
                    objectNamed("portState").kind shouldBe MibObject.Kind.COLUMN
                    objectNamed("exampleName").kind shouldBe MibObject.Kind.SCALAR
                }

                it("resolves types through textual conventions") {
                    objectNamed("exampleName").dataType shouldBe SnmpDataType.OCTET_STRING
                    objectNamed("exampleName").displayHint shouldBe "255a"
                    objectNamed("portState").dataType shouldBe SnmpDataType.INT32
                    objectNamed("portState").enums[2L] shouldBe "down"
                    objectNamed("portRowStatus").enums[6L] shouldBe "destroy"
                    objectNamed("portPackets").dataType shouldBe SnmpDataType.COUNTER32
                    objectNamed("legacyCount").dataType shouldBe SnmpDataType.COUNTER32
                    objectNamed("legacyDescr").dataType shouldBe SnmpDataType.OCTET_STRING
                }

                it("resolves numeric, qualified and unqualified names with instances") {
                    val portState3 = Oid.parse("$example.1.3.1.2.3")

                    index.resolve("$example.1.3.1.2.3") shouldBe
                        MibIndex.Resolution.Resolved(portState3)
                    index.resolve("EXAMPLE-MIB::portState.3") shouldBe
                        MibIndex.Resolution.Resolved(portState3)
                    index.resolve("portState.3") shouldBe MibIndex.Resolution.Resolved(portState3)
                    index.resolve("iso") shouldBe MibIndex.Resolution.Resolved(Oid.parse("1"))
                }

                it("names any OID by its nearest known ancestor") {
                    index.symbolicName(Oid.parse("$example.1.3.1.2.7")) shouldBe
                        "EXAMPLE-MIB::portState.7"
                    index.symbolicName(Oid.parse("$example.9.1")) shouldBe
                        "EXAMPLE-MIB::exampleMib.9.1"
                    index.symbolicName(Oid.parse("1.3.6.1")) shouldBe "SNMPv2-SMI::internet"
                }

                it("displays a scalar's value by the scalar's name") {
                    index.nearest(Oid.parse("$example.1.1.0"))?.displayName shouldBe "exampleName"
                    index.nearest(Oid.parse("$example.1.3.1.2.7"))?.displayName shouldBe
                        "portState.7"
                    index.nearest(Oid.parse("$example.1.1.0.4"))?.displayName shouldBe
                        "exampleName.0.4"
                }

                it("keeps descriptions") {
                    objectNamed("exampleName").description shouldBe "A name."
                    objectNamed("portState").description shouldBe "State."
                }

                it("resolves a name to its standard definition when vendors reuse it") {
                    val vendor =
                        """
                        VENDOR-MIB DEFINITIONS ::= BEGIN
                        IMPORTS enterprises FROM SNMPv2-SMI;
                        sysDescr OBJECT IDENTIFIER ::= { enterprises 66666 1 }
                        END
                        """
                    val reused = mibIndexOf("vendor.mib" to vendor)

                    reused.resolve("sysDescr.0") shouldBe
                        MibIndex.Resolution.Resolved(Oid.parse("1.3.6.1.2.1.1.1.0"))
                    reused.resolve("VENDOR-MIB::sysDescr.0") shouldBe
                        MibIndex.Resolution.Resolved(Oid.parse("1.3.6.1.4.1.66666.1.0"))
                }

                it("explains names it cannot resolve") {
                    index
                        .resolve("noSuchObject.1")
                        .shouldBeInstanceOf<MibIndex.Resolution.Unknown>()
                    index
                        .resolve("OTHER-MIB::portState")
                        .shouldBeInstanceOf<MibIndex.Resolution.Unknown>()
                    index.resolve("portState.x").shouldBeInstanceOf<MibIndex.Resolution.Unknown>()
                }

                it("rejects names that more than one OID uses") {
                    val clash =
                        """
                        CLASH-MIB DEFINITIONS ::= BEGIN
                        IMPORTS enterprises FROM SNMPv2-SMI;
                        portState OBJECT IDENTIFIER ::= { enterprises 77777 }
                        END
                        """
                    val clashing = mibIndexOf("example.mib" to EXAMPLE_MIB, "clash.mib" to clash)

                    val resolution = clashing.resolve("portState.3")

                    resolution.shouldBeInstanceOf<MibIndex.Resolution.Ambiguous>()
                    resolution.candidates shouldContainExactlyInAnyOrder
                        listOf("EXAMPLE-MIB::portState", "CLASH-MIB::portState")
                    clashing.resolve("CLASH-MIB::portState.3") shouldBe
                        MibIndex.Resolution.Resolved(Oid.parse("1.3.6.1.4.1.77777.3"))
                }

                it("prefers the object definition when two modules name one OID") {
                    val alias =
                        """
                        ALIAS-MIB DEFINITIONS ::= BEGIN
                        IMPORTS enterprises FROM SNMPv2-SMI;
                        aliasName OBJECT IDENTIFIER ::= { enterprises 99999 1 1 }
                        END
                        """
                    val aliased = mibIndexOf("alias.mib" to alias, "example.mib" to EXAMPLE_MIB)

                    aliased.symbolicName(Oid.parse("$example.1.1.0")) shouldBe
                        "EXAMPLE-MIB::exampleName.0"
                    aliased.resolve("ALIAS-MIB::aliasName.0") shouldBe
                        MibIndex.Resolution.Resolved(Oid.parse("$example.1.1.0"))
                }

                it("names a shared node after the module that defines objects beneath it") {
                    val redeclaring =
                        """
                        LATER-MIB DEFINITIONS ::= BEGIN
                        IMPORTS MODULE-IDENTITY, enterprises FROM SNMPv2-SMI;
                        laterMib MODULE-IDENTITY
                            LAST-UPDATED "203001010000Z"
                            ORGANIZATION "Later"
                            CONTACT-INFO "nobody"
                            DESCRIPTION "Redeclares a node."
                            ::= { enterprises 99998 }
                        exampleObjects OBJECT IDENTIFIER ::= { enterprises 99999 1 }
                        END
                        """
                    val shared =
                        mibIndexOf("later.mib" to redeclaring, "example.mib" to EXAMPLE_MIB)

                    shared.symbolicName(Oid.parse("$example.1")) shouldBe
                        "EXAMPLE-MIB::exampleObjects"
                }

                it("names a scalar's instance after the scalar") {
                    val instance =
                        """
                        INSTANCE-MIB DEFINITIONS ::= BEGIN
                        IMPORTS exampleName FROM EXAMPLE-MIB;
                        exampleNameInstance OBJECT IDENTIFIER ::= { exampleName 0 }
                        END
                        """
                    val named = mibIndexOf("example.mib" to EXAMPLE_MIB, "instance.mib" to instance)

                    named.symbolicName(Oid.parse("$example.1.1.0")) shouldBe
                        "EXAMPLE-MIB::exampleName.0"
                    named.resolve("exampleNameInstance") shouldBe
                        MibIndex.Resolution.Resolved(Oid.parse("$example.1.1.0"))
                }

                it("uses the newest revision of a module") {
                    val older =
                        EXAMPLE_MIB.replace("202401010000Z", "201901010000Z")
                            .replace("::= { exampleObjects 1 }", "::= { exampleObjects 9 }")
                    val revised = mibIndexOf("new.mib" to EXAMPLE_MIB, "old.mib" to older)

                    revised.resolve("exampleName") shouldBe
                        MibIndex.Resolution.Resolved(Oid.parse("$example.1.1"))
                    revised.problems.map { it.message }.any { it.contains("also defined") } shouldBe
                        true
                }

                it("reports imports from modules that are not loaded") {
                    index.problems.map { it.message }.any { it.contains("LEGACY-TC-MIB") } shouldBe
                        true
                }
            }
        },
    )
