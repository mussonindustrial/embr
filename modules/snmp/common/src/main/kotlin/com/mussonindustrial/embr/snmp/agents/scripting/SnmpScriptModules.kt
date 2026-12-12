package com.mussonindustrial.embr.snmp.agents.scripting

import com.mussonindustrial.embr.common.IgnitionScope
import com.mussonindustrial.embr.common.docs.DocBundle
import com.mussonindustrial.embr.common.scripting.ScriptModule
import com.mussonindustrial.embr.common.scripting.ScriptModules

object SnmpScriptModules : ScriptModules {
    val agent =
        ScriptModule(
            path = SnmpAgentScriptModule.PATH,
            functions = SnmpAgentScriptModule::class,
            scopes = IgnitionScope.ALL,
            docs =
                DocBundle(
                    SnmpAgentScriptModule.BUNDLE_PREFIX,
                    SnmpAgentScriptModule::class.java.name.replace('.', '/'),
                ),
        )

    override val all = listOf(agent)
}
