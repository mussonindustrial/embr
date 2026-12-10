package com.mussonindustrial.ignition.embr.periscope.scripting

import com.mussonindustrial.embr.common.IgnitionScope
import com.mussonindustrial.embr.common.docs.DocBundle
import com.mussonindustrial.embr.common.scripting.ScriptModule
import com.mussonindustrial.embr.common.scripting.ScriptModules
import com.mussonindustrial.ignition.embr.periscope.Meta

object PeriscopeScriptModules : ScriptModules {
    private const val PATH = "system.perspective"
    private val docs = DocBundle(Meta.BUNDLE_PREFIX, "localization")
    private val scopes = setOf(IgnitionScope.GATEWAY)

    val javaScript = ScriptModule(PATH, JavaScriptFunctions::class, scopes, docs)
    val queue = ScriptModule(PATH, QueueFunctions::class, scopes, docs)

    override val all = listOf(javaScript, queue)
}
