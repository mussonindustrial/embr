package com.mussonindustrial.embr.snmp.util

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.util.concurrent.CompletableFuture

class LargestAcceptedSearchTest :
    DescribeSpec(
        {
            fun search(limit: Int, maximum: Int, probed: MutableList<Int> = mutableListOf()) =
                searchLargestAccepted(1, 1, 2, maximum) { size ->
                    probed += size
                    CompletableFuture.completedFuture(size.takeIf { it <= limit })
                }

            describe("searchLargestAccepted") {
                it("finds the largest accepted size") {
                    search(limit = 37, maximum = 1000).join() shouldBe 37
                }

                it("stops at the maximum when every size is accepted") {
                    search(limit = Int.MAX_VALUE, maximum = 25).join() shouldBe 25
                }

                it("keeps the first accepted size when nothing larger is accepted") {
                    search(limit = 1, maximum = 25).join() shouldBe 1
                }

                it("doubles until the first rejection, then searches between") {
                    val probed = mutableListOf<Int>()

                    search(limit = 5, maximum = 25, probed).join()

                    probed shouldContainExactly listOf(2, 4, 8, 6, 5)
                }
            }
        },
    )
