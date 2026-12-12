package com.mussonindustrial.embr.thermo.scripting

import com.mussonindustrial.embr.common.IgnitionScope
import com.mussonindustrial.embr.common.docs.DocBundle
import com.mussonindustrial.embr.common.scripting.ScriptModule
import com.mussonindustrial.embr.common.scripting.ScriptModules
import com.mussonindustrial.embr.thermo.IF97PyArgOverloads
import com.mussonindustrial.embr.thermo.scriptModulePath

object ThermoScriptModules : ScriptModules {
    val if97 =
        ScriptModule(
            path = "$scriptModulePath.if97",
            functions = IF97ScriptModuleImpl::class,
            scopes = IgnitionScope.ALL,
            docs =
                DocBundle(
                    IF97ScriptModuleImpl.BUNDLE_PREFIX,
                    IF97ScriptModule::class.java.name.replace('.', '/'),
                ),
            overloads = IF97PyArgOverloads.functions,
        )

    override val all = listOf(if97)
}
