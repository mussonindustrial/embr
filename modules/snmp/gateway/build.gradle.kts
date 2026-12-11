plugins {
    id("embr.build.ignition-module-library")
}

group = "com.mussonindustrial.embr.snmp"

dependencies {
    compileOnly(libs.bundles.gateway)
    compileOnly(projects.libraries.core.common)
    modlImplementation(projects.libraries.core.gateway)
    compileOnly(projects.modules.snmp.common)
    modlImplementation(libs.snmp4j)
    testImplementation(libs.bundles.gateway)
    testImplementation(projects.libraries.core.common)
    testImplementation(projects.modules.snmp.common)
    testImplementation(libs.snmp4j)
    testImplementation(libs.kotest.junit)
    testImplementation(libs.kotest.assertions.core)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    maxHeapSize = System.getenv("EMBR_SNMP_TEST_HEAP")?.takeIf { it.isNotBlank() } ?: "4g"
    environment("EMBR_SNMP_TEST_AGENT", System.getenv("EMBR_SNMP_TEST_AGENT") ?: "")
    environment("EMBR_SNMP_TEST_AGENT_WRITES", System.getenv("EMBR_SNMP_TEST_AGENT_WRITES") ?: "")
}
