
plugins {
    id("embr.build.ignition-module")
}

ignitionModule {
    name.set("Embr Periscope")
    moduleDescription.set("Design extensions and enhancements for Perspective.")
    id.set("com.mussonindustrial.embr.periscope")
    fileName.set("Embr-Periscope-Ignition83-${version}.modl")
    freeModule.set(true)
    requiredIgnitionVersion.set(libs.versions.ignition.sdk)
    license.set("license.html")

    projectScopes.putAll(
        mapOf(
            ":modules:periscope:common" to "GD",
            ":modules:periscope:gateway" to "G",
            ":modules:periscope:designer" to "D",
        ),
    )

    moduleDependencySpecs {
        register("com.inductiveautomation.perspective") {
            scope = "GD"
            required = true
        }
    }

    hooks.putAll(
        mapOf(
            "com.mussonindustrial.ignition.embr.periscope.PeriscopeGatewayHook" to "G",
            "com.mussonindustrial.ignition.embr.periscope.PeriscopeDesignerHook" to "D",
        ),
    )
}
moduleReference { javascript.from(project(":modules:periscope:web").tasks.named("javascriptReference")) }
