plugins {
    id("recto.jvm-app")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    application
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass = "dev.recto.spike.lists.MainKt"
}

dependencies {
    implementation(projects.shared.data)
    implementation(libs.compose.foundation)
    implementation(libs.coroutines.core)
}
