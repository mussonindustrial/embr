package com.mussonindustrial.embr.snmp.util

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.time.Duration

class BackoffTest :
    DescribeSpec(
        {
            val backoff = Backoff(Duration.ofSeconds(5), Duration.ofSeconds(30))

            describe("Backoff") {
                it("starts at its initial wait") { backoff.wait shouldBe Duration.ofSeconds(5) }

                it("doubles its wait up to the maximum") {
                    generateSequence(backoff) { it.next() }
                        .take(5)
                        .map { it.wait }
                        .toList() shouldBe
                        listOf(5L, 10L, 20L, 30L, 30L).map { Duration.ofSeconds(it) }
                }

                it("returns to its initial wait when reset") {
                    backoff.next().next().reset().wait shouldBe Duration.ofSeconds(5)
                }
            }
        },
    )
