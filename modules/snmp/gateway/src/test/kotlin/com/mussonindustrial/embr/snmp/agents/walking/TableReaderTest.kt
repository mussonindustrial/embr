package com.mussonindustrial.embr.snmp.agents.walking

import com.mussonindustrial.embr.snmp.agents.values.SnmpResult
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.testing.FakeAgent
import com.mussonindustrial.embr.snmp.testing.IF_DESCR
import com.mussonindustrial.embr.snmp.testing.IF_SPEED
import com.mussonindustrial.embr.snmp.testing.client
import com.mussonindustrial.embr.snmp.testing.withInterfaceTable
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.util.concurrent.TimeUnit
import org.snmp4j.smi.OID

class TableReaderTest :
    DescribeSpec(
        {
            fun FakeAgent.readTable(lower: String? = null, upper: String? = null) =
                TableReader(client().walker)
                    .read(
                        listOf(Oid.parse(IF_DESCR), Oid.parse(IF_SPEED)),
                        lower?.let { Oid.parse(it) },
                        upper?.let { Oid.parse(it) },
                    )
                    .get(10, TimeUnit.SECONDS)

            describe("TableReader") {
                it("assembles one row per index with a cell per column") {
                    val rows = FakeAgent().withInterfaceTable(rows = 3).readTable()

                    rows.map { row -> row.map { it.oid.numeric } } shouldContainExactly
                        (1..3).map { listOf("$IF_DESCR.$it", "$IF_SPEED.$it") }
                }

                it("keeps rows above the lower bound and up to the upper bound") {
                    val rows =
                        FakeAgent().withInterfaceTable(rows = 5).readTable(lower = "1", upper = "4")

                    rows.map { it.first().oid.index } shouldContainExactly listOf(2, 3, 4)
                }

                it("stops walking each column at the upper bound") {
                    val agent = FakeAgent().withInterfaceTable(rows = 1000)

                    agent.readTable(upper = "4")

                    agent.requests.size shouldBe 2
                }

                it("fills cells missing from a row with noSuchInstance") {
                    val agent = FakeAgent().withInterfaceTable(rows = 2)
                    agent.mib.remove(OID("$IF_SPEED.2"))

                    val rows = agent.readTable()

                    rows[1][1].value shouldBe SnmpResult.NotFound
                }
            }
        },
    )
