plugins {
    id("embr.build.ignition-module-library")
}

group = "com.mussonindustrial.embr.periscope"

dependencies {
    compileOnly(libs.bundles.perspectiveGateway)
    compileOnly(projects.libraries.core.common)
    modlImplementation(projects.libraries.core.gateway)
    compileOnly(projects.libraries.perspective.common)
    modlImplementation(projects.libraries.perspective.gateway)
    compileOnly(projects.modules.periscope.common)
    modlImplementation(projects.modules.periscope.web)
    compileOnly(libs.jetty.server)
    compileOnly(libs.jetty.servlet)
    compileOnly(libs.jetty.servlets)
    modlImplementation(projects.libraries.core.servlets)
    testImplementation(libs.bundles.perspectiveGateway)
    testImplementation(projects.modules.periscope.common)
    testImplementation(libs.kotest.junit)
    testImplementation(libs.kotest.assertions.core)
}

tasks.withType<Test>().configureEach { useJUnitPlatform() }
