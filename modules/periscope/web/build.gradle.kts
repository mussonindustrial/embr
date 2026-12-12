import com.github.gradle.node.task.NodeTask

plugins {
    id("embr.build.ignition-webjar")
}

group = "com.mussonindustrial.embr.periscope"

val javascriptReference =
    tasks.register<NodeTask>("javascriptReference") {
        group = "documentation"
        description = "Writes the TypeDoc reference of Periscope's JavaScript API."
        dependsOn(rootProject.tasks.named("yarnInstall"))
        val output = layout.buildDirectory.file("reference/javascript.json")
        script.set(file("scripts/javascriptReference.mts"))
        args.set(output.map { listOf(it.asFile.path) })
        inputs.dir("src")
        inputs.dir(rootProject.file("libraries/javascript/perspective-client/src"))
        inputs.file("scripts/javascriptReference.mts")
        outputs.file(output)
    }
