plugins {
    id("recto.jvm-app")
    application
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass = "dev.recto.spike.storage.MainKt"
}

dependencies {
    implementation(libs.coroutines.core)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
}
