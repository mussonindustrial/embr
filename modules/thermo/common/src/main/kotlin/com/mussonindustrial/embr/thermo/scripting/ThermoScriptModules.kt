package com.mussonindustrial.embr.thermo.scripting

import com.mussonindustrial.embr.common.scripting.ScriptDocBundle
import com.mussonindustrial.embr.common.scripting.ScriptModule
import com.mussonindustrial.embr.common.scripting.ScriptModules
import com.mussonindustrial.embr.common.scripting.ScriptScope
import com.mussonindustrial.embr.thermo.scriptModulePath

object ThermoScriptModules : ScriptModules {
    val if97 =
        ScriptModule(
            path = "$scriptModulePath.if97",
            functions = IF97ScriptModuleImpl::class,
            scopes = ScriptScope.ALL,
            docs =
                ScriptDocBundle(
                    IF97ScriptModuleImpl.BUNDLE_PREFIX,
                    IF97ScriptModule::class.java.name.replace('.', '/'),
                ),
        )

    override val all = listOf(if97)
}
