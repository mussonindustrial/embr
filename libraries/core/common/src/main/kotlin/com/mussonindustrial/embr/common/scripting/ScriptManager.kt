package com.mussonindustrial.embr.common.scripting

import com.inductiveautomation.ignition.common.script.ScriptManager
import com.inductiveautomation.ignition.common.script.hints.PropertiesFileDocProvider
import com.mussonindustrial.embr.common.IgnitionScope

fun ScriptManager.addScriptModule(module: ScriptModule, functions: Any, scope: IgnitionScope) {
    require(scope in module.scopes) { "${module.path} is not available in the $scope scope" }
    require(module.functions.isInstance(functions)) {
        "${functions::class.qualifiedName} does not provide ${module.functions.qualifiedName}"
    }

    module.docs.register(module.functions)
    this.addScriptModule(module.path, functions, PropertiesFileDocProvider())
}
