package com.mussonindustrial.embr.reference

import com.inductiveautomation.ignition.common.gson.GsonBuilder
import java.io.File

fun main(args: Array<String>) {
    val arguments = ReferenceArguments.parse(args)
    val loader = Thread.currentThread().contextClassLoader

    val reference =
        ModuleReference(
            formatVersion = REFERENCE_FORMAT_VERSION,
            module = arguments.module,
            components = findComponentReferences(listClassNames(arguments.moduleJars), loader),
        )

    arguments.outputDirectory.mkdirs()
    arguments.outputDirectory
        .resolve("reference.json")
        .writeText(GsonBuilder().setPrettyPrinting().serializeNulls().create().toJson(reference))
    arguments.outputDirectory
        .resolve("index.html")
        .writeText(documentationIndexHtml(arguments.module, arguments.docsUrl))
    println("Wrote ${reference.components.size} components to ${arguments.outputDirectory}")
}

data class ReferenceArguments(
    val outputDirectory: File,
    val docsUrl: String,
    val module: ModuleInfo,
    val moduleJars: List<File>,
) {
    companion object {
        fun parse(args: Array<String>): ReferenceArguments {
            val options = args.toList().chunked(2).groupBy({ it[0] }, { it[1] })
            fun single(name: String) =
                options[name]?.single() ?: error("Missing required argument $name")
            return ReferenceArguments(
                outputDirectory = File(single("--output-directory")),
                docsUrl = single("--docs-url"),
                module =
                    ModuleInfo(
                        id = single("--id"),
                        name = single("--name"),
                        version = single("--version"),
                        description = single("--description"),
                        requiredIgnitionVersion = single("--required-ignition-version"),
                    ),
                moduleJars = options["--module-jar"].orEmpty().map(::File),
            )
        }
    }
}
