package com.mussonindustrial.embr.snmp.agents.discovery

import com.mussonindustrial.embr.snmp.model.Oid
import com.mussonindustrial.embr.snmp.testing.MutableClock
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import java.time.Duration

class OidTreeTest :
    DescribeSpec(
        {
            fun oids(vararg dotted: String) = dotted.map { Oid.parse(it) }

            fun OidTree.childNames(oid: String) =
                presentedChildren(Oid.parse(oid)).map { it.displayName }

            val mib2Leaves =
                oids(
                    "1.3.6.1.2.1.1.1.0",
                    "1.3.6.1.2.1.1.5.0",
                    "1.3.6.1.2.1.2.2.1.2.1",
                    "1.3.6.1.2.1.2.2.1.2.2",
                    "1.3.6.1.4.1.248.1.0",
                )

            describe("OidTree") {
                it("collapses chains of single children that are fully known") {
                    val tree = OidTree(MutableClock())

                    tree.replaceSubtree(Oid.parse("1"), mib2Leaves)

                    tree.childNames("") shouldContainExactly listOf("1.3.6.1")
                    tree.childNames("1.3.6.1") shouldContainExactly listOf("2.1", "4.1.248.1.0")
                    tree.childNames("1.3.6.1.2.1") shouldContainExactly listOf("1", "2.2.1.2")
                    tree.snapshot(Oid.parse("1.3.6.1.2.1.2.2.1.2"))?.displayName shouldBe "2.2.1.2"
                }

                it("does not collapse nodes whose children are not known yet") {
                    val tree = OidTree(MutableClock())

                    tree.insertLeaves(oids("1.3.6.1.2.1.1.1.0"))

                    tree.childNames("1") shouldContainExactly listOf("3")
                    tree.snapshot(Oid.parse("1.3"))?.isFolder shouldBe true
                    tree.snapshot(Oid.parse("1.3.6.1.2.1.1.1.0"))?.isFolder shouldBe false
                }

                it("keeps presenting a node the way it was first presented") {
                    val tree = OidTree(MutableClock())
                    tree.insertLeaves(oids("1.3.6.1.2.1.1.1.0"))
                    tree.childNames("1") shouldContainExactly listOf("3")

                    tree.replaceSubtree(Oid.parse("1"), oids("1.3.6.1.2.1.1.1.0"))

                    tree.childNames("1") shouldContainExactly listOf("3")
                    tree.snapshot(Oid.parse("1.3"))?.displayName shouldBe "3"
                }

                it("drops nodes that a complete walk no longer returns") {
                    val tree = OidTree(MutableClock())
                    tree.replaceSubtree(
                        Oid.parse("1.3.6.1.2.1.2"),
                        oids("1.3.6.1.2.1.2.2.1.2.1", "1.3.6.1.2.1.2.2.1.2.2"),
                    )

                    tree.replaceSubtree(Oid.parse("1.3.6.1.2.1.2"), oids("1.3.6.1.2.1.2.2.1.2.1"))

                    tree.snapshot(Oid.parse("1.3.6.1.2.1.2.2.1.2.2")).shouldBeNull()
                    tree.size shouldBe 11
                }

                it("marks only the subtrees a partial walk has passed as known") {
                    val tree = OidTree(MutableClock())
                    tree.insertLeaves(oids("1.3.6.1.2.1.1.1.0", "1.3.6.1.2.1.2.1.0"))

                    tree.markKnownBefore(Oid.parse("1.3.6.1.2.1"), Oid.parse("1.3.6.1.2.1.2.1.0"))

                    tree.snapshot(Oid.parse("1.3.6.1.2.1.1"))?.areChildrenKnown shouldBe true
                    tree.snapshot(Oid.parse("1.3.6.1.2.1.2"))?.areChildrenKnown shouldBe false
                }

                it("forgets the least recently browsed subtrees beyond its capacity") {
                    val tree = OidTree(MutableClock(), capacity = 12)
                    tree.replaceSubtree(
                        Oid.parse("1.3.6.1.2.1.1"),
                        oids("1.3.6.1.2.1.1.1.0", "1.3.6.1.2.1.1.5.0"),
                    )
                    tree.markLoaded(Oid.parse("1.3.6.1.2.1.1"))

                    tree.replaceSubtree(
                        Oid.parse("1.3.6.1.2.1.2"),
                        oids("1.3.6.1.2.1.2.1.0", "1.3.6.1.2.1.2.3.0"),
                    )
                    tree.markLoaded(Oid.parse("1.3.6.1.2.1.2"))

                    tree.childNames("1.3.6.1.2.1.1").shouldBeEmpty()
                    tree.childNames("1.3.6.1.2.1.2") shouldContainExactly listOf("1.0", "3.0")
                }

                it("never forgets warm nodes") {
                    val tree = OidTree(MutableClock(), capacity = 1)
                    tree.replaceSubtree(
                        Oid.parse("1.3.6.1.2.1.1"),
                        oids("1.3.6.1.2.1.1.1.0", "1.3.6.1.2.1.1.5.0"),
                    )

                    tree.markWarm(Oid.parse("1.3.6.1.2.1.1"))
                    tree.markLoaded(Oid.parse("1.3.6.1.2.1.1"))

                    tree.childNames("1.3.6.1.2.1.1") shouldContainExactly listOf("1.0", "5.0")
                }

                it("forgets subtrees that have not been browsed for a while") {
                    val clock = MutableClock()
                    val tree = OidTree(clock)
                    tree.replaceSubtree(Oid.parse("1.3.6.1.2.1.1"), oids("1.3.6.1.2.1.1.1.0"))
                    tree.markLoaded(Oid.parse("1.3.6.1.2.1.1"))

                    clock.advance(Duration.ofMinutes(31))
                    tree.evictIdle(Duration.ofMinutes(30))

                    tree.snapshot(Oid.parse("1.3.6.1.2.1.1"))?.areChildrenKnown shouldBe false
                    tree.childNames("1.3.6.1.2.1.1").shouldBeEmpty()
                }
            }
        },
    )
