package com.mussonindustrial.embr.snmp.agents.opc.browse

import com.mussonindustrial.embr.snmp.model.Oid
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

class OidNodePathTest :
    DescribeSpec(
        {
            describe("OidNodePath") {
                it("reads an OID node path") {
                    OidNodePath.parse("1.3.6.1") shouldBe OidNodePath(Oid.parse("1.3.6.1"), null)
                }

                it("reads an OID property path") {
                    val path = OidNodePath.parse("1.3.6.1/DataType")
                    path shouldBe OidNodePath(Oid.parse("1.3.6.1"), "DataType")
                    path?.toIdentifier() shouldBe "1.3.6.1/DataType"
                }

                it("ignores paths that are not OIDs") {
                    OidNodePath.parse("Diagnostics/Status").shouldBeNull()
                }
            }
        },
    )
