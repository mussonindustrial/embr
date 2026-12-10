package embr.build

import java.text.SimpleDateFormat
import java.util.Date
import libs

plugins {
    id("embr.build.kotlin-library")
    alias(libs.plugins.ignition.module)
}

fun buildTime(): String {
    return SimpleDateFormat("yyyyMMddHH").format(Date())
}

val snapshot = providers.gradleProperty("snapshot").orNull
val snapshotQualifier = if (snapshot == null) "" else "-SNAPSHOT"

ignitionModule { moduleVersion.set("${version}.${buildTime()}$snapshotQualifier") }

afterEvaluate {
    if (snapshot != null) {
        val fileName = ignitionModule.fileName.get().removeSuffix(".modl")
        ignitionModule.fileName.set("$fileName-SNAPSHOT-$snapshot.modl")
    }
}

tasks.deployModl { hostGateway = "http://localhost:8088" }

tasks.writeModuleXml { foldJars = true }

val referenceExtractor: Configuration by configurations.creating

dependencies { referenceExtractor(project(":libraries:reference")) }

evaluationDependsOnChildren()

val moduleReference = extensions.create<ModuleReferenceExtension>("moduleReference")

val referencedProjects = listOf("common", "gateway").mapNotNull { findProject(it) }
val referencedJars = referencedProjects.map { scope ->
    scope.tasks.named<Jar>("jar").flatMap { it.archiveFile }
}
val moduleReferenceDirectory = layout.buildDirectory.dir("reference")
val ignitionLine =
    ignitionModule.requiredIgnitionVersion.map { version ->
        val (major, minor) = version.split(".")
        if (major.toInt() >= 2027) major else "$major.$minor"
    }
val docsUrl = ignitionLine.map { line ->
    "https://docs.mussonindustrial.com/embr/${project.name}/$line/"
}

val generateModuleReference =
    tasks.register<JavaExec>("generateModuleReference") {
        group = "ignition module"
        description = "Writes reference.json describing the module, and its documentation index."
        mainClass.set("com.mussonindustrial.embr.reference.MainKt")
        classpath(referenceExtractor, referencedJars)
        referencedProjects.forEach { scope ->
            classpath(
                scope.configurations.named("runtimeClasspath"),
                scope.configurations.named("compileClasspath"),
            )
        }
        inputs.files(referencedJars)
        inputs.files(moduleReference.javascript)
        inputs.property("moduleId", ignitionModule.id)
        inputs.property("moduleName", ignitionModule.name)
        inputs.property("moduleVersion", version.toString())
        inputs.property("docsUrl", docsUrl)
        outputs.dir(moduleReferenceDirectory)
        argumentProviders.add(
            CommandLineArgumentProvider {
                listOf(
                    "--output-directory",
                    moduleReferenceDirectory.get().asFile.path,
                    "--docs-url",
                    docsUrl.get(),
                    "--id",
                    ignitionModule.id.get(),
                    "--name",
                    ignitionModule.name.get(),
                    "--version",
                    version.toString(),
                    "--description",
                    ignitionModule.moduleDescription.get(),
                    "--required-ignition-version",
                    ignitionModule.requiredIgnitionVersion.get(),
                ) +
                    referencedJars.flatMap { listOf("--module-jar", it.get().asFile.path) } +
                    moduleReference.javascript.files.flatMap {
                        listOf("--javascript-reference", it.path)
                    }
            },
        )
    }

ignitionModule {
    documentationFiles.from(generateModuleReference)
    documentationIndex.set("index.html")
}
