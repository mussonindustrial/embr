package com.mussonindustrial.ignition.embr.periscope.resources

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ComponentOwnersTest :
    DescribeSpec(
        {
            describe("findComponentOwners") {
                it("gives each id to the component that has it") {
                    val owners =
                        findComponentOwners(
                            mapOf("components/Card" to "card", "components/Button" to "button"),
                        )

                    owners shouldBe
                        mapOf("button" to "components/Button", "card" to "components/Card")
                }

                it("gives a shared id to the first path") {
                    val owners =
                        findComponentOwners(
                            mapOf("components/Second" to "card", "components/First" to "card"),
                        )

                    owners shouldBe mapOf("card" to "components/First")
                }

                it("orders paths by case, capitals first") {
                    val owners =
                        findComponentOwners(
                            mapOf("components/alpha" to "card", "components/Zeta" to "card"),
                        )

                    owners shouldBe mapOf("card" to "components/Zeta")
                }

                it("leaves out ids that are not valid") {
                    val owners =
                        findComponentOwners(
                            mapOf("components/Empty" to "", "components/Spaced" to "not valid"),
                        )

                    owners shouldBe emptyMap()
                }
            }
        },
    )
