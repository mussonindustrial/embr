package com.mussonindustrial.embr.reference

import com.inductiveautomation.ignition.common.BundleUtil
import com.inductiveautomation.ignition.common.script.hints.JythonElement
import com.inductiveautomation.ignition.common.script.hints.PropertiesFileDocProvider
import com.inductiveautomation.ignition.common.script.typing.CompletionDescriptor
import com.mussonindustrial.embr.common.scripting.ScriptModule
import com.mussonindustrial.embr.common.scripting.ScriptModules
import java.lang.reflect.Method

private const val OBJECT_INSTANCE = "INSTANCE"

fun ClassLoader.findScriptModuleReferences(classNames: List<String>): List<ScriptModuleReference> {
    val modules = classNames.mapNotNull { this.loadScriptModules(it) }.flatMap { it.all }
    modules.forEach { it.registerDocs() }
    return modules
        .groupBy { it.path }
        .map { (path, modulesAtPath) -> modulesAtPath.toReference(path) }
        .sortedBy { it.path }
}

private fun ClassLoader.loadScriptModules(className: String): ScriptModules? {
    val candidate = Class.forName(className, false, this)
    if (!ScriptModules::class.java.isAssignableFrom(candidate) || candidate.isInterface) {
        return null
    }
    return candidate.getField(OBJECT_INSTANCE).get(null) as ScriptModules
}

private fun ScriptModule.registerDocs() {
    BundleUtil.get().addBundle(docs.name, functions.java.classLoader, docs.path)
}

private fun List<ScriptModule>.toReference(path: String): ScriptModuleReference {
    val docProvider = PropertiesFileDocProvider()
    return ScriptModuleReference(
        path = path,
        scopes = this.flatMap { it.scopes }.distinct().sorted().map { it.name.lowercase() },
        functions =
            this.flatMap { it.documentedFunctions() }
                .mapNotNull { docProvider.getMethodDescriptor(path, it)?.toReference() }
                .sortedBy { it.name },
    )
}

private fun ScriptModule.documentedFunctions(): List<Method> {
    return functions.java.methods.filter { it.isAnnotationPresent(JythonElement::class.java) }
}

private fun CompletionDescriptor.Method.toReference(): ScriptFunctionReference {
    return ScriptFunctionReference(
        name = this.name,
        description = this.description,
        parameters = this.parameters.map { it.toReference() },
        returns = this.returnType?.let { ScriptReturnReference(it.name, it.description) },
        deprecation = this.deprecation?.message,
    )
}

private fun CompletionDescriptor.Parameter.toReference(): ScriptParameterReference {
    return ScriptParameterReference(
        name = this.name,
        type = this.type?.name,
        description = this.description,
        optional = this.optional,
        default = this.default,
    )
}
