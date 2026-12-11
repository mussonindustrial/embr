package com.mussonindustrial.embr.snmp.mibs

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

class MibParserTest :
    DescribeSpec(
        {
            fun parse(text: String) = MibParser(text, "test.mib").parse()

            describe("MibParser") {
                it("reads a module's imports, revision and definitions") {
                    val module = parse(EXAMPLE_MIB).modules.single()

                    module.name shouldBe "EXAMPLE-MIB"
                    module.imports["DisplayString"] shouldBe "SNMPv2-TC"
                    module.revision shouldBe "202401010000Z"
                    module.isSmiV2 shouldBe true
                    module.problems.shouldBeEmpty()
                    module.values.map { it.name } shouldContainExactly
                        listOf(
                            "exampleMib",
                            "exampleObjects",
                            "exampleName",
                            "exampleTemperature",
                            "portTable",
                            "portEntry",
                            "portIndex",
                            "portState",
                            "portPackets",
                            "portRowStatus",
                            "portStateChanged",
                            "exampleCompliance",
                            "exampleGroup",
                        )
                }

                it("reads object clauses") {
                    val values = parse(EXAMPLE_MIB).modules.single().values.associateBy { it.name }

                    values.getValue("exampleTemperature").units shouldBe "degrees Celsius"
                    values.getValue("exampleName").access shouldBe "read-write"
                    values.getValue("portEntry").index shouldBe listOf("portIndex")
                    values.getValue("portTable").syntax?.entryType shouldBe "PortEntry"
                }

                it("reads textual conventions with enumerations") {
                    val type = parse(EXAMPLE_MIB).modules.single().types.getValue("PortState")

                    type.syntax.enums shouldBe mapOf(1L to "up", 2L to "down", 3L to "testing")
                }

                it("reads SMIv1 modules and skips trap definitions") {
                    val module = parse(LEGACY_MIB).modules.single()

                    module.isSmiV2 shouldBe false
                    module.values.map { it.name } shouldContainExactly
                        listOf("legacy", "legacyDescr", "legacyCount")
                }

                it("skips a broken definition and keeps the rest") {
                    val broken =
                        EXAMPLE_MIB.replace(
                            "exampleTemperature OBJECT-TYPE\n    SYNTAX Integer32 (-40..125)",
                            "exampleTemperature OBJECT-TYPE\n    SYNTAX ( ) ( ",
                        )

                    val result = parse(broken).modules.single()

                    result.problems shouldHaveSize 1
                    result.problems.single().message shouldContain "EXAMPLE-MIB"
                    result.values.map { it.name } shouldContainExactly
                        listOf(
                            "exampleMib",
                            "exampleObjects",
                            "exampleName",
                            "portTable",
                            "portEntry",
                            "portIndex",
                            "portState",
                            "portPackets",
                            "portRowStatus",
                            "portStateChanged",
                            "exampleCompliance",
                            "exampleGroup",
                        )
                }

                it("reads several modules in one file") {
                    parse(EXAMPLE_MIB + "\n" + LEGACY_MIB).modules.map { it.name } shouldBe
                        listOf("EXAMPLE-MIB", "LEGACY-MIB")
                }

                it("reports a file without a module") {
                    val result = parse("this is not a MIB")

                    result.modules.shouldBeEmpty()
                    result.problems shouldHaveSize 1
                }
            }
        },
    )
