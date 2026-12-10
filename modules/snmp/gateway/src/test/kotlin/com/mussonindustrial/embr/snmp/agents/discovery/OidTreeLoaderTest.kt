package com.mussonindustrial.embr.snmp.agents.discovery

import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.testing.FakeAgent
import com.mussonindustrial.embr.snmp.testing.channel
import com.mussonindustrial.embr.snmp.testing.withSystemGroup
import com.mussonindustrial.embr.snmp.testing.withVendorSubtree
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.time.Clock
import java.util.concurrent.TimeUnit
import org.snmp4j.smi.OID
import org.snmp4j.smi.OctetString

class OidTreeLoaderTest :
    DescribeSpec(
        {
            describe("OidTreeLoader") {
                it("lists children that come before ones the tree already holds") {
                    val agent = FakeAgent().withSystemGroup().withVendorSubtree()
                    agent.mib[OID("1.3.6.1.1.1.0")] = OctetString("directory")
                    val tree = OidTree(Clock.systemUTC())
                    tree.insertLeaves(listOf(OID("1.3.6.1.4.1.248.11.2.1.0")))

                    OidTreeLoader(agent.channel(), tree)
                        .listChildren(OID("1.3.6.1"), RequestPriority.Interactive)
                        .get(10, TimeUnit.SECONDS)

                    tree.presentedChildren(OID("1.3.6.1")).map { it.oid } shouldContainExactly
                        listOf(OID("1.3.6.1.1"), OID("1.3.6.1.2"), OID("1.3.6.1.4"))
                }

                it("lists every top-level arc the agent serves") {
                    val agent = FakeAgent().withSystemGroup()
                    agent.mib[OID("1.0.8802.1.1.2.1.1.1.0")] = OctetString("lldp")
                    agent.mib[OID("2.5.4.3.0")] = OctetString("joint")
                    val tree = OidTree(Clock.systemUTC())
                    val loader = OidTreeLoader(agent.channel(), tree)

                    loader
                        .listChildren(OID(), RequestPriority.Interactive)
                        .get(10, TimeUnit.SECONDS)
                    loader
                        .listChildren(OID("1"), RequestPriority.Interactive)
                        .get(10, TimeUnit.SECONDS)

                    loader.failedLoadCount shouldBe 0
                    tree.snapshot(OID())?.areChildrenKnown shouldBe true
                    tree.snapshot(OID("1"))?.areChildrenKnown shouldBe true
                }

                it("never asks for arcs an agent could read as negative") {
                    val agent = FakeAgent().withSystemGroup().withVendorSubtree()

                    OidTreeLoader(agent.channel(), OidTree(Clock.systemUTC()))
                        .listChildren(OID("1.3.6.1"), RequestPriority.Interactive)
                        .get(10, TimeUnit.SECONDS)

                    agent.requests
                        .flatMap { request ->
                            request.variableBindings.flatMap { it.oid.value.toList() }
                        }
                        .filter { it < 0 }
                        .shouldBeEmpty()
                }
            }
        },
    )
