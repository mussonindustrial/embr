package com.mussonindustrial.ignition.embr.periscope.resources.compiler

import com.mussonindustrial.ignition.embr.periscope.PeriscopeGson
import com.mussonindustrial.ignition.embr.periscope.js.DesignerWebBridge
import java.util.concurrent.CompletableFuture

abstract class AbstractCompiler(private val bridge: DesignerWebBridge) : Compiler {

    abstract val service: String

    override fun compile(request: CompileRequest): CompletableFuture<CompileResult> =
        bridge.invoke(service, "compile", PeriscopeGson.toJson(request)) {
            PeriscopeGson.fromJson(it, CompileResult::class.java)
        }

    override fun format(request: FormatRequest): CompletableFuture<FormatResult> =
        bridge.invoke(service, "format", PeriscopeGson.toJson(request)) {
            PeriscopeGson.fromJson(it, FormatResult::class.java)
        }
}
