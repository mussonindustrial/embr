package com.mussonindustrial.embr.snmp.agents.requests.walk

import com.mussonindustrial.embr.snmp.agents.objects.SnmpResult
import com.mussonindustrial.embr.snmp.model.Snmp4jOid
import com.mussonindustrial.embr.snmp.testing.FakeAgent
import com.mussonindustrial.embr.snmp.testing.IF_DESCR
import com.mussonindustrial.embr.snmp.testing.IF_SPEED
import com.mussonindustrial.embr.snmp.testing.channel
import com.mussonindustrial.embr.snmp.testing.withInterfaceTable
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.util.concurrent.TimeUnit
import org.snmp4j.smi.Null
import org.snmp4j.smi.OID

class TableReaderTest :
    DescribeSpec(
        {
            fun FakeAgent.readTable(lower: String? = null, upper: String? = null) =
                TableReader(SubtreeWalker(channel()))
                    .read(
                        listOf(Snmp4jOid(IF_DESCR), Snmp4jOid(IF_SPEED)),
                        lower?.let { Snmp4jOid(it) },
                        upper?.let { Snmp4jOid(it) },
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

                it("fills cells missing from a row with noSuchInstance") {
                    val agent = FakeAgent().withInterfaceTable(rows = 2)
                    agent.mib.remove(OID("$IF_SPEED.2"))

                    val rows = agent.readTable()

                    rows[1][1].value shouldBe SnmpResult.Value(Null.noSuchInstance)
                }
            }
        },
    )
