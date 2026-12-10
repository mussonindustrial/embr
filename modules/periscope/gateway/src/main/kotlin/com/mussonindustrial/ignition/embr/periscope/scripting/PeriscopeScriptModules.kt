package com.mussonindustrial.ignition.embr.periscope.scripting

import com.mussonindustrial.embr.common.scripting.ScriptDocBundle
import com.mussonindustrial.embr.common.scripting.ScriptModule
import com.mussonindustrial.embr.common.scripting.ScriptModules
import com.mussonindustrial.embr.common.scripting.ScriptScope
import com.mussonindustrial.ignition.embr.periscope.Meta

object PeriscopeScriptModules : ScriptModules {
    private const val PATH = "system.perspective"
    private val docs = ScriptDocBundle(Meta.BUNDLE_PREFIX, "localization")
    private val scopes = setOf(ScriptScope.GATEWAY)

    val javaScript = ScriptModule(PATH, JavaScriptFunctions::class, scopes, docs)
    val queue = ScriptModule(PATH, QueueFunctions::class, scopes, docs)

    override val all = listOf(javaScript, queue)
}
