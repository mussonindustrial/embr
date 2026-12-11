package com.mussonindustrial.embr.snmp.util

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class RulesTest :
    DescribeSpec(
        {
            describe("Rules") {
                it("responds to an observation with its rule") {
                    val seen = mutableListOf<String>()
                    val rules = rules<MutableList<String>, String> { on<String> { add(it) } }

                    rules.respond(seen, "observed")

                    seen shouldBe listOf("observed")
                }

                it("ignores an observation without a rule") {
                    val seen = mutableListOf<Any>()
                    val rules = rules<MutableList<Any>, Any> { on<String> { add(it) } }

                    rules.respond(seen, 42)

                    seen shouldBe emptyList()
                }

                it("refuses a second rule for the same observation") {
                    shouldThrow<IllegalStateException> {
                        rules<Unit, String> {
                            on<String> {}
                            on<String> {}
                        }
                    }
                }
            }
        },
    )
