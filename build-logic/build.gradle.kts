plugins {
    `kotlin-dsl`
}

// Every plugin the build uses comes from here, so each is loaded once and they can see each other.
// Declaring one with a version in a module or the root build file breaks the Android plugin.
dependencies {
    implementation(libs.plugin.agp)
    implementation(libs.plugin.compose)
    implementation(libs.plugin.compose.compiler)
    implementation(libs.plugin.hot.reload)
    implementation(libs.plugin.kotlin)
    implementation(libs.plugin.ksp)
    implementation(libs.plugin.ktlint)
    implementation(libs.plugin.room)
    implementation(libs.plugin.serialization)
}
