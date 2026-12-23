import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi

plugins {
    id("recto.kmp-library")
}

kotlin {
    jvm {
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        binaries { executable { mainClass = "dev.recto.spike.anki.MainKt" } }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.okio)
            implementation(libs.sqlite.bundled)
            implementation(libs.zstd.okio)
        }
    }
}
