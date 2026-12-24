plugins {
    id("flashdance.kmp-library")
    id("flashdance.notices")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    android {
        androidResources { enable = true }
    }
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "FlashdanceUi"
            isStatic = true
        }
    }
    sourceSets {
        commonMain.dependencies {
            api(projects.shared.core)
            api(projects.shared.data)
            api(projects.shared.io)
            api(projects.shared.sync)
            api(libs.compose.foundation)
            api(libs.compose.runtime)
            api(libs.compose.ui)
            implementation(libs.compose.animation)
            implementation(libs.compose.resources)
            implementation(libs.coroutines.core)
            implementation(libs.lifecycle.compose)
            implementation(libs.navigation3)
        }
        jvmTest {
            kotlin.srcDir("../core/src/testFixtures/kotlin")
            // The made-up Anki packages.
            kotlin.srcDir("../io/src/testFixtures/kotlin")
            languageSettings.optIn("androidx.compose.ui.test.ExperimentalTestApi")
            dependencies {
                implementation(libs.compose.ui.test)
                implementation(libs.sqlite.bundled)
                implementation(libs.zstd.okio)
                implementation(libs.serialization.json)
            }
        }
    }
}

compose.resources {
    packageOfResClass = "dev.flashdance.ui.res"
}

tasks.named<Test>("jvmTest") {
    // The classes do not share anything, and most of their time is spent waiting for the first frame.
    maxParallelForks = 4
    // Without these Gradle calls the test up to date when a stored screenshot changes.
    inputs.files(fileTree("src/jvmTest/screenshots")).withPathSensitivity(PathSensitivity.RELATIVE)
    val update = providers.environmentVariable("FLASHDANCE_UPDATE_SCREENSHOTS").orElse("0")
    inputs.property("updateScreenshots", update)
}
