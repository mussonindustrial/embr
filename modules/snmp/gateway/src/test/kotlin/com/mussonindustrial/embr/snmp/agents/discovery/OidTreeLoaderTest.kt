package com.mussonindustrial.embr.snmp.agents.discovery

import com.mussonindustrial.embr.snmp.agents.scheduling.RequestPriority
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.testing.FakeAgent
import com.mussonindustrial.embr.snmp.testing.client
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
                    tree.insertLeaves(listOf(Oid.parse("1.3.6.1.4.1.248.11.2.1.0")))

                    agent
                        .client()
                        .let { OidTreeLoader(it.walker, it.childWalker, tree) }
                        .listChildren(Oid.parse("1.3.6.1"), RequestPriority.INTERACTIVE)
                        .get(10, TimeUnit.SECONDS)

                    tree.presentedChildren(Oid.parse("1.3.6.1")).map { it.oid } shouldContainExactly
                        listOf(
                            Oid.parse("1.3.6.1.1"),
                            Oid.parse("1.3.6.1.2"),
                            Oid.parse("1.3.6.1.4"),
                        )
                }

                it("lists every top-level arc the agent serves") {
                    val agent = FakeAgent().withSystemGroup()
                    agent.mib[OID("1.0.8802.1.1.2.1.1.1.0")] = OctetString("lldp")
                    agent.mib[OID("2.5.4.3.0")] = OctetString("joint")
                    val tree = OidTree(Clock.systemUTC())
                    val loader =
                        agent.client().let { OidTreeLoader(it.walker, it.childWalker, tree) }

                    loader
                        .listChildren(Oid.ROOT, RequestPriority.INTERACTIVE)
                        .get(10, TimeUnit.SECONDS)
                    loader
                        .listChildren(Oid.parse("1"), RequestPriority.INTERACTIVE)
                        .get(10, TimeUnit.SECONDS)

                    loader.failedLoadCount shouldBe 0
                    tree.snapshot(Oid.ROOT)?.areChildrenKnown shouldBe true
                    tree.snapshot(Oid.parse("1"))?.areChildrenKnown shouldBe true
                }

                it("never asks for arcs an agent could read as negative") {
                    val agent = FakeAgent().withSystemGroup().withVendorSubtree()

                    agent
                        .client()
                        .let {
                            OidTreeLoader(it.walker, it.childWalker, OidTree(Clock.systemUTC()))
                        }
                        .listChildren(Oid.parse("1.3.6.1"), RequestPriority.INTERACTIVE)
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
