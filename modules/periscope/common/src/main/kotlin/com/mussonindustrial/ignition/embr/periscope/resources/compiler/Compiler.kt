package com.mussonindustrial.ignition.embr.periscope.resources.compiler

import java.util.concurrent.CompletableFuture

interface Compiler {

    val version: String

    fun compile(request: CompileRequest): CompletableFuture<CompileResult>

    fun format(request: FormatRequest): CompletableFuture<FormatResult>
}
