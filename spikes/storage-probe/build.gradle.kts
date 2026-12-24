plugins {
    id("flashdance.jvm-app")
    application
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass = "dev.flashdance.spike.storage.MainKt"
}

dependencies {
    implementation(libs.coroutines.core)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
}
