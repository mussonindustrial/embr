package com.mussonindustrial.embr.common.scripting

import com.inductiveautomation.ignition.common.BundleUtil
import com.inductiveautomation.ignition.common.script.ScriptManager
import com.inductiveautomation.ignition.common.script.hints.PropertiesFileDocProvider

fun ScriptManager.addScriptModule(module: ScriptModule, functions: Any, scope: ScriptScope) {
    require(scope in module.scopes) { "${module.path} is not available in the $scope scope" }
    require(module.functions.isInstance(functions)) {
        "${functions::class.qualifiedName} does not provide ${module.functions.qualifiedName}"
    }

    BundleUtil.get()
        .addBundle(module.docs.name, module.functions.java.classLoader, module.docs.path)
    this.addScriptModule(module.path, functions, PropertiesFileDocProvider())
}
