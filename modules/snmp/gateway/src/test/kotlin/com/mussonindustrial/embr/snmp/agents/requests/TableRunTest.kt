package com.mussonindustrial.embr.snmp.agents.requests

import com.mussonindustrial.embr.snmp.model.Oid
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe

class TableRunTest :
    DescribeSpec(
        {
            val ifEntry = "1.3.6.1.2.1.2.2.1"

            fun oids(vararg texts: String) = texts.map { Oid.parse(it) }

            describe("TableRun.split") {
                it("groups several rows of one table into a run by column") {
                    val (runs, rest) =
                        TableRun.split(
                            oids(
                                "$ifEntry.2.2",
                                "$ifEntry.2.1",
                                "$ifEntry.5.1",
                                "1.3.6.1.2.1.1.3.0",
                            ),
                        )

                    runs shouldBe
                        listOf(
                            TableRun(
                                mapOf(
                                    Oid.parse("$ifEntry.2") to oids("$ifEntry.2.1", "$ifEntry.2.2"),
                                    Oid.parse("$ifEntry.5") to oids("$ifEntry.5.1"),
                                ),
                            ),
                        )
                    rest shouldBe oids("1.3.6.1.2.1.1.3.0")
                }

                it("leaves one row of a table for a GET") {
                    val (runs, rest) = TableRun.split(oids("$ifEntry.2.1", "$ifEntry.5.1"))

                    runs shouldBe emptyList()
                    rest shouldContainExactlyInAnyOrder oids("$ifEntry.2.1", "$ifEntry.5.1")
                }

                it("keeps scalars out of runs") {
                    val (runs, rest) =
                        TableRun.split(oids("1.3.6.1.2.1.1.3.0", "1.3.6.1.2.1.1.5.0"))

                    runs shouldBe emptyList()
                    rest.size shouldBe 2
                }
            }
        },
    )
