package com.mussonindustrial.ignition.embr.periscope.js

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldBeSortedBy
import io.kotest.matchers.shouldBe

class ClientResourceImportRewriterTest :
    DescribeSpec(
        {
            val base = "/data/embr-periscope"

            fun rewriteModule(source: String): RewrittenModule {
                return ClientResourceImportRewriter("demo", "abc", "components/Card")
                    .rewriteModule(source)
            }

            fun specifiers(module: RewrittenModule): List<String> {
                return module.imports.map {
                    module.source.substring(it.range.first, it.range.last + 1)
                }
            }

            describe("ClientResourceImportRewriter") {
                it("rewrites project and relative imports to client resources") {
                    val module =
                        rewriteModule(
                            """
                            import a from '@/lib/util';
                            import b from './Button';
                            import c from '../shared/theme';
                            """
                                .trimIndent(),
                        )

                    specifiers(module) shouldBe
                        listOf(
                            "$base/client-resource/demo/abc/lib/util",
                            "$base/client-resource/demo/abc/components/Button",
                            "$base/client-resource/demo/abc/shared/theme",
                        )
                }

                it("reports the resource each import refers to") {
                    val module =
                        rewriteModule(
                            """
                            import a from '@/lib/util';
                            import b from './Button';
                            import c from '../shared/theme';
                            const d = await import('@/lazy/Panel');
                            """
                                .trimIndent(),
                        )

                    module.imports.map { it.resourcePath } shouldBe
                        listOf("lib/util", "components/Button", "shared/theme", "lazy/Panel")
                }

                it("reports no resource for other imports") {
                    val module =
                        rewriteModule(
                            """
                            import { toast } from 'system:periscope';
                            import data from '@webdev/api/data';
                            import remote from 'https://example.com/remote.js';
                            import absolute from '/res/absolute.js';
                            import unknown from 'unknown-package';
                            """
                                .trimIndent(),
                        )

                    module.imports.map { it.resourcePath } shouldBe List(5) { null }
                    specifiers(module) shouldBe
                        listOf(
                            "$base/system-module/abc/periscope",
                            "/main/system/webdev/demo/api/data",
                            "https://example.com/remote.js",
                            "/res/absolute.js",
                            "unknown-package",
                        )
                }

                it("leaves a relative import that escapes the project") {
                    val module = rewriteModule("import a from '../../outside';")

                    specifiers(module) shouldBe listOf("../../outside")
                    module.imports.map { it.resourcePath } shouldBe listOf(null)
                }

                it("reports imports in source order without overlap") {
                    val module =
                        rewriteModule(
                            "import a from '@/a'; import b from './b'; export * from 'system:periscope';",
                        )

                    module.imports.shouldBeSortedBy { it.range.first }
                    module.imports.zipWithNext().all { (first, second) ->
                        first.range.last < second.range.first
                    } shouldBe true
                }

                it("counts ranges in UTF-16 code units") {
                    val module = rewriteModule("const face = '\uD83D\uDE00'; import a from '@/a';")

                    specifiers(module) shouldBe listOf("$base/client-resource/demo/abc/a")
                    module.imports.single().range.first shouldBe module.source.indexOf("/data")
                }

                it("returns the same source from rewrite") {
                    val source = "import a from '@/a'; import b from './b';"
                    val rewriter = ClientResourceImportRewriter("demo", "abc", "components/Card")

                    rewriter.rewrite(source) shouldBe rewriter.rewriteModule(source).source
                }
            }
        },
    )
