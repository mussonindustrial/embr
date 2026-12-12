package com.mussonindustrial.embr.common.scripting

import com.inductiveautomation.ignition.common.script.hints.PropertiesFileDocProvider
import java.lang.reflect.Method

class ScriptModuleDocProvider(module: ScriptModule) : PropertiesFileDocProvider() {
    private val overloads = module.overloads.associateBy { it.name }

    override fun getMethodDescription(method: Method): String? {
        val description = super.getMethodDescription(method)
        val overload = overloads[method.name] ?: return description
        val calls = overload.signatures.joinToString("<br>") { it.keywordCall(method.name) }
        return "$description<br><br><b>Accepted parameters:</b><br>$calls"
    }

    private fun FunctionSignature.keywordCall(name: String): String {
        return parameters.joinToString(", ", "$name(", ")") { "${it.name}=${it.name}" }
    }
}
