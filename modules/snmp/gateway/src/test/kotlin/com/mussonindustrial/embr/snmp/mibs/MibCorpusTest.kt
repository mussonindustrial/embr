package com.mussonindustrial.embr.snmp.mibs

import com.mussonindustrial.embr.snmp.model.Oid
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.fileSize
import kotlin.io.path.outputStream
import kotlin.system.measureTimeMillis

class MibCorpusTest :
    DescribeSpec(
        {
            val folder = System.getenv("EMBR_SNMP_MIB_CORPUS")?.takeUnless { it.isBlank() }

            describe("The MIB corpus in $folder").config(enabled = folder != null) {
                val catalog = Files.createTempFile("mibs", ".catalog")
                val millis = measureTimeMillis {
                    catalog.outputStream().use {
                        MibCompiler.compile(MibCompiler.sourcesIn(Path.of(folder!!)), it)
                    }
                }
                val before = usedMemory()
                val index = MibCompiler.open(catalog)
                index.nearest(Oid.parse("1.3.6.1.2.1.2.2.1.8.3"))
                val retained = (usedMemory() - before) / 1_048_576
                println(
                    "Compiled ${index.modules.size} modules, ${index.size} objects in $millis ms " +
                        "into ${catalog.fileSize() / 1_048_576} MB, retaining $retained MB once opened",
                )
                index.problems.forEach { println("  $it") }

                it("parses every module") {
                    index.problems
                        .filter { it.line > 0 && "Cannot resolve" !in it.message }
                        .shouldBeEmpty()
                }

                it("names standard objects") {
                    index.resolve("IF-MIB::ifOperStatus.3") shouldBe
                        MibIndex.Resolution.Resolved(Oid.parse("1.3.6.1.2.1.2.2.1.8.3"))
                    index.resolve("sysDescr.0") shouldBe
                        MibIndex.Resolution.Resolved(Oid.parse("1.3.6.1.2.1.1.1.0"))
                    index.symbolicName(Oid.parse("1.3.6.1.2.1.31.1.1.1.6.2")) shouldBe
                        "IF-MIB::ifHCInOctets.2"
                    index.symbolicName(Oid.parse("1")) shouldBe "SNMPv2-SMI::iso"
                }
            }
        },
    )

private fun usedMemory(): Long {
    repeat(3) { System.gc() }
    val runtime = Runtime.getRuntime()
    return runtime.totalMemory() - runtime.freeMemory()
}
