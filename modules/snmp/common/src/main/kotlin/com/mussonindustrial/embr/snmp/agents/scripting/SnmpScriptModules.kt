package com.mussonindustrial.embr.snmp.agents.scripting

import com.mussonindustrial.embr.common.scripting.ScriptDocBundle
import com.mussonindustrial.embr.common.scripting.ScriptModule
import com.mussonindustrial.embr.common.scripting.ScriptModules
import com.mussonindustrial.embr.common.scripting.ScriptScope

object SnmpScriptModules : ScriptModules {
    val agent =
        ScriptModule(
            path = SnmpAgentScriptModule.PATH,
            functions = SnmpAgentScriptModule::class,
            scopes = ScriptScope.ALL,
            docs =
                ScriptDocBundle(
                    SnmpAgentScriptModule.BUNDLE_PREFIX,
                    SnmpAgentScriptModule::class.java.name.replace('.', '/'),
                ),
        )

    override val all = listOf(agent)
}
