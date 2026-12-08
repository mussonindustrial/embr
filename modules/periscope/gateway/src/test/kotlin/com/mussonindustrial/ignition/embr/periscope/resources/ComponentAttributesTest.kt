package com.mussonindustrial.ignition.embr.periscope.resources

import com.inductiveautomation.ignition.common.gson.JsonParser
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ComponentAttributesTest :
    DescribeSpec(
        {
            fun read(json: String): ComponentAttributes {
                return ComponentAttributes.fromJson(JsonParser.parseString(json))
            }

            describe("ComponentAttributes.fromJson") {
                it("reads each attribute") {
                    val attributes =
                        read(
                            """{"id":"card","name":"Card","palettePath":"Layout","hidden":true}""",
                        )

                    attributes shouldBe ComponentAttributes("card", "Card", "Layout", true)
                }

                it("leaves a missing attribute at its default") {
                    read("""{"id":"card"}""") shouldBe ComponentAttributes(id = "card")
                }

                it("reads a null attribute as its default") {
                    read("""{"id":null,"hidden":null}""") shouldBe ComponentAttributes.EMPTY
                }

                it("reads an attribute of the wrong shape as its default") {
                    read("""{"id":{"nested":true},"name":["a"]}""") shouldBe
                        ComponentAttributes.EMPTY
                }

                it("reads anything but an object as no attributes") {
                    read("""["card"]""") shouldBe ComponentAttributes.EMPTY
                    ComponentAttributes.fromJson(null) shouldBe ComponentAttributes.EMPTY
                }
            }
        },
    )
