package com.mussonindustrial.embr.snmp.mibs

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldBeEmpty

class BundledMibsTest :
    DescribeSpec(
        {
            val link = MibCompiler.link(MibSource.bundled)

            describe("The bundled IETF and IANA MIBs") {
                it("give each name a single OID") {
                    link
                        .names()
                        .toList()
                        .groupBy { it.name }
                        .filterValues { names -> names.map { it.oid }.distinct().size > 1 }
                        .map { (name, names) -> "$name: ${names.map { it.qualifiedName }}" }
                        .shouldBeEmpty()
                }

                it("import only from each other") {
                    link
                        .problems()
                        .filter { "not loaded" in it.message || "Cannot resolve" in it.message }
                        .map { it.toString() }
                        .shouldBeEmpty()
                }
            }
        },
    )
