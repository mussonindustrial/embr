package com.mussonindustrial.embr.reference

import com.inductiveautomation.ignition.common.gson.GsonBuilder
import com.inductiveautomation.ignition.common.gson.JsonParser
import java.io.File

private const val REFERENCE_FILE = "reference.json"
private const val DOCUMENTATION_INDEX_FILE = "index.html"

fun main(args: Array<String>) {
    val arguments = ReferenceArguments.parse(args)
    val loader = Thread.currentThread().contextClassLoader
    val classNames = arguments.moduleJars.flatMap { it.listClassNames() }

    val reference =
        ModuleReference(
            formatVersion = REFERENCE_FORMAT_VERSION,
            module = arguments.module,
            components = loader.findComponentReferences(classNames),
            scriptModules = loader.findScriptModuleReferences(classNames),
            expressionFunctions = loader.findExpressionFunctionReferences(classNames),
            javascript =
                arguments.javascriptReference?.reader()?.use { JsonParser.parseReader(it) },
        )

    val gson = GsonBuilder().setPrettyPrinting().serializeNulls().create()
    arguments.outputDirectory.mkdirs()
    arguments.outputDirectory.resolve(REFERENCE_FILE).writeText(gson.toJson(reference))
    arguments.outputDirectory
        .resolve(DOCUMENTATION_INDEX_FILE)
        .writeText(documentationIndexHtml(arguments.module, arguments.docsUrl))

    println(
        "Wrote ${reference.components.size} components, ${reference.scriptModules.size} script modules and ${reference.expressionFunctions.size} expression functions to ${arguments.outputDirectory}",
    )
}

data class ReferenceArguments(
    val outputDirectory: File,
    val docsUrl: String,
    val module: ModuleInfo,
    val moduleJars: List<File>,
    val javascriptReference: File?,
) {
    companion object {
        fun parse(args: Array<String>): ReferenceArguments {
            val options = args.toList().chunked(2).groupBy({ it[0] }, { it[1] })
            return ReferenceArguments(
                outputDirectory = File(options.single("--output-directory")),
                docsUrl = options.single("--docs-url"),
                module =
                    ModuleInfo(
                        id = options.single("--id"),
                        name = options.single("--name"),
                        version = options.single("--version"),
                        description = options.single("--description"),
                        requiredIgnitionVersion = options.single("--required-ignition-version"),
                    ),
                moduleJars = options["--module-jar"].orEmpty().map { File(it) },
                javascriptReference = options["--javascript-reference"]?.single()?.let { File(it) },
            )
        }

        private fun Map<String, List<String>>.single(name: String): String {
            return this[name]?.single() ?: throw IllegalArgumentException("missing argument $name")
        }
    }
}
