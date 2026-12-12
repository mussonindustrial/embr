package com.mussonindustrial.embr.reference

import com.inductiveautomation.ignition.common.script.hints.JythonElement
import com.inductiveautomation.ignition.common.script.hints.PropertiesFileDocProvider
import com.inductiveautomation.ignition.common.script.typing.CompletionDescriptor
import com.mussonindustrial.embr.common.IgnitionScope
import com.mussonindustrial.embr.common.scripting.PyArgOverload
import com.mussonindustrial.embr.common.scripting.ScriptModule
import com.mussonindustrial.embr.common.scripting.ScriptModules
import java.lang.reflect.Method

fun ClassLoader.findScriptModuleReferences(classNames: List<String>): List<ScriptModuleReference> {
    val modules = classNames.mapNotNull { this.loadObject<ScriptModules>(it) }.flatMap { it.all }
    modules.forEach { it.docs.register(it.functions) }
    return modules
        .groupBy { it.path }
        .map { (path, modulesAtPath) -> modulesAtPath.toReference(path) }
        .sortedBy { it.path }
}

private fun List<ScriptModule>.toReference(path: String): ScriptModuleReference {
    val docProvider = PropertiesFileDocProvider()
    val overloads = this.flatMap { it.overloads }.associateBy { it.name }
    return ScriptModuleReference(
        path = path,
        scopes = this.flatMap { it.scopes }.distinct().sorted().map(IgnitionScope::label),
        functions =
            this.flatMap { it.documentedFunctions() }
                .mapNotNull { docProvider.getMethodDescriptor(path, it) }
                .map { it.toReference(overloads[it.name]) }
                .sortedBy { it.name },
    )
}

private fun ScriptModule.documentedFunctions(): List<Method> {
    return functions.java.methods.filter { it.isAnnotationPresent(JythonElement::class.java) }
}

private fun CompletionDescriptor.Method.toReference(
    overload: PyArgOverload<*>?,
): ScriptFunctionReference {
    return ScriptFunctionReference(
        name = this.name,
        description = this.description,
        parameters = this.parameters.map { it.toReference() },
        overloads =
            overload?.signatures.orEmpty().map { signature ->
                signature.parameters.map { it.name }
            },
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
