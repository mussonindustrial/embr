plugins {
    id("embr.build.kotlin-library")
}

dependencies {
    implementation(libs.bundles.common)
    implementation(libs.bundles.perspectiveCommon)
    implementation(projects.libraries.core.common)
    implementation(projects.libraries.perspective.common)
}
