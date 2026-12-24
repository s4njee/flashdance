import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi

plugins {
    id("flashdance.kmp-library")
}

kotlin {
    jvm {
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        binaries { executable { mainClass = "dev.flashdance.spike.anki.MainKt" } }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.okio)
            implementation(libs.sqlite.bundled)
            implementation(libs.zstd.okio)
        }
    }
}
