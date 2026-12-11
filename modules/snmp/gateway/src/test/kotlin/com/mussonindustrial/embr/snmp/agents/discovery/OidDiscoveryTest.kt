package com.mussonindustrial.embr.snmp.agents.discovery

import com.mussonindustrial.embr.snmp.agents.scheduling.SnmpAgentRequestScheduler
import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.testing.FAST_SCHEDULER_LIMITS
import com.mussonindustrial.embr.snmp.testing.FakeAgent
import com.mussonindustrial.embr.snmp.testing.IF_DESCR
import com.mussonindustrial.embr.snmp.testing.SYSTEM
import com.mussonindustrial.embr.snmp.testing.VENDOR
import com.mussonindustrial.embr.snmp.testing.client
import com.mussonindustrial.embr.snmp.testing.withInterfaceTable
import com.mussonindustrial.embr.snmp.testing.withSystemGroup
import com.mussonindustrial.embr.snmp.testing.withVendorSubtree
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import java.time.Clock
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.snmp4j.smi.Integer32
import org.snmp4j.smi.OID

class OidDiscoveryTest :
    DescribeSpec(
        {
            fun switchAgent() =
                FakeAgent().withSystemGroup().withInterfaceTable(rows = 4).withVendorSubtree()

            fun FakeAgent.discovery(
                limits: SnmpAgentRequestScheduler.Limits = FAST_SCHEDULER_LIMITS,
            ): OidDiscovery = OidDiscovery(client(limits = limits), Clock.systemUTC())

            fun OidDiscovery.childNames(oid: String) = browse(Oid.parse(oid)).map { it.displayName }

            describe("OidDiscovery") {
                it("warms the top of the tree so the first browse is already known") {
                    val discovery = switchAgent().discovery()

                    discovery.warmUp().get(10, TimeUnit.SECONDS)

                    discovery.childNames("") shouldContainExactly listOf("1.3.6.1")
                    discovery.childNames("1.3.6.1") shouldContainExactly listOf("2.1", "4.1.248")
                    discovery.childNames("1.3.6.1.2.1") shouldContainExactly listOf("1", "2.2.1")
                    discovery.tree.snapshot(Oid.parse(VENDOR))?.areChildrenKnown shouldBe true
                }

                it("warms the top of any tree, not only the internet subtree") {
                    val agent = FakeAgent()
                    agent.mib[OID("1.0.8802.1.1.2.1.1.1.0")] = Integer32(4)
                    agent.mib[OID("1.0.8802.1.1.2.1.1.2.0")] = Integer32(30)
                    val discovery = agent.discovery()

                    discovery.warmUp().get(10, TimeUnit.SECONDS)
                    val requestsAfterWarmUp = agent.requests.size

                    discovery.childNames("") shouldContainExactly listOf("1.0.8802.1.1.2.1.1")
                    discovery.childNames("1.0.8802.1.1.2.1.1") shouldContainExactly
                        listOf("1.0", "2.0")
                    agent.requests.size shouldBe requestsAfterWarmUp
                }

                it("collapses chains the first time a folder is browsed") {
                    val discovery = switchAgent().discovery()

                    discovery.childNames("") shouldContainExactly listOf("1.3.6.1")
                    discovery.childNames("1.3.6.1") shouldContainExactly listOf("2.1", "4.1.248")
                }

                it("presents the top of the tree the same way after browsing deeper") {
                    val discovery = switchAgent().discovery()
                    val firstNames = discovery.childNames("")

                    discovery.childNames("1.3.6.1.2.1")

                    discovery.childNames("") shouldContainExactly firstNames
                }

                it("loads the children of a node the first time it is browsed") {
                    val discovery = switchAgent().discovery()

                    discovery.childNames(SYSTEM) shouldContainExactly
                        listOf("1.0", "2.0", "3.0", "5.0")
                }

                it("lists at most the maximum number of children") {
                    val discovery = FakeAgent().withInterfaceTable(rows = 600).discovery()

                    discovery.browse(Oid.parse(IF_DESCR)) shouldHaveSize OidTreeLoader.MAX_CHILDREN
                }

                it("waits for a slow agent instead of answering without children") {
                    val agent = switchAgent()
                    agent.responseDelay = Duration.ofSeconds(1)

                    agent.discovery().childNames(SYSTEM) shouldContainExactly
                        listOf("1.0", "2.0", "3.0", "5.0")
                }

                it("answers every browse of a loading folder once it has loaded") {
                    val agent = switchAgent()
                    agent.responseDelay = Duration.ofSeconds(1)
                    val discovery = agent.discovery()

                    val browses =
                        List(3) { CompletableFuture.supplyAsync { discovery.childNames(SYSTEM) } }

                    browses.forEach {
                        it.get(10, TimeUnit.SECONDS) shouldContainExactly
                            listOf("1.0", "2.0", "3.0", "5.0")
                    }
                }

                it("prepares every folder of one browse at the same time") {
                    val agent = switchAgent()
                    agent.responseDelay = Duration.ofMillis(500)
                    val folders = listOf(Oid.parse(SYSTEM), Oid.parse(VENDOR))

                    val concurrent = FAST_SCHEDULER_LIMITS.copy(initialInFlight = 2)

                    val oneFolder = timeToPrepare(agent.discovery(concurrent), folders.take(1))
                    val twoFolders = timeToPrepare(agent.discovery(concurrent), folders)

                    twoFolders shouldBeLessThan oneFolder.multipliedBy(3).dividedBy(2)
                }

                it("counts a discovery the agent does not answer") {
                    val agent = switchAgent()
                    agent.isReachable = false
                    val discovery = agent.discovery()

                    discovery.browse(Oid.parse(SYSTEM)) shouldHaveSize 0
                    discovery.failedLoadCount shouldBe 1
                }

                it("does not turn a value into a folder when it is browsed") {
                    val discovery = switchAgent().discovery()

                    discovery.browse(Oid.parse("$SYSTEM.5.0")) shouldHaveSize 0

                    discovery.tree.snapshot(Oid.parse("$SYSTEM.5.0")).shouldBeNull()
                }
            }
        },
    )

private fun timeToPrepare(discovery: OidDiscovery, folders: List<Oid>): Duration {
    val started = System.nanoTime()
    discovery.prepareToBrowse(folders)
    return Duration.ofNanos(System.nanoTime() - started)
}
