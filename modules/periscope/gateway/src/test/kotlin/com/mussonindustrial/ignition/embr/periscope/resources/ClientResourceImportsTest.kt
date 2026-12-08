package com.mussonindustrial.ignition.embr.periscope.resources

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ClientResourceImportsTest :
    DescribeSpec(
        {
            describe("ClientResourceImports") {
                it("separates resources from modules") {
                    val imports =
                        ClientResourceImports.find(
                            "components/Card",
                            """
                            import * as React from 'react';
                            import { toast } from 'system:periscope';
                            import a from '@/lib/util';
                            import b from './Button';
                            import c from '../shared/theme';
                            """
                                .trimIndent(),
                        )

                    imports.resources shouldBe
                        listOf("lib/util", "components/Button", "shared/theme")
                    imports.modules shouldBe listOf("react", "system:periscope")
                }

                it("keeps a resource apart from a module of the same name") {
                    val imports =
                        ClientResourceImports.find(
                            "components/Card",
                            "import a from '@/react'; import b from 'react';",
                        )

                    imports.resources shouldBe listOf("react")
                    imports.modules shouldBe listOf("react")
                }

                it("lists each import once") {
                    val imports =
                        ClientResourceImports.find(
                            "components/Card",
                            """
                            import a from '@/components/Button';
                            import b from './Button';
                            import c from 'react';
                            export * from 'react';
                            """
                                .trimIndent(),
                        )

                    imports.resources shouldBe listOf("components/Button")
                    imports.modules shouldBe listOf("react")
                }

                it("leaves out imports that are neither") {
                    val imports =
                        ClientResourceImports.find(
                            "Card",
                            """
                            import a from '../outside';
                            import b from 'https://example.com/remote.js';
                            import c from '/res/absolute.js';
                            """
                                .trimIndent(),
                        )

                    imports.resources shouldBe emptyList()
                    imports.modules shouldBe emptyList()
                }
            }
        },
    )
