import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi

plugins {
    id("flashdance.kmp-library")
    id("com.google.devtools.ksp")
    id("androidx.room3")
}

kotlin {
    jvm {
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        binaries {
            // `./gradlew :shared:data:runJvm --args="sample/flashdance.db"`: see AGENTS.md.
            executable { mainClass = "dev.flashdance.data.SampleToolKt" }
        }
    }
    sourceSets {
        commonMain.dependencies {
            api(projects.shared.core)
            api(libs.okio)
            implementation(libs.datastore.preferences)
            implementation(libs.room.runtime)
            implementation(libs.coroutines.core)
            implementation(libs.sqlite.bundled)
            implementation(libs.zstd.okio)
        }
        commonTest {
            kotlin.srcDir("../core/src/testFixtures/kotlin")
            dependencies {
                implementation(libs.coroutines.test)
            }
        }
        getByName("androidDeviceTest").dependencies {
            implementation(libs.test.runner)
        }
        jvmTest.dependencies {
            implementation(libs.serialization.json)
        }
    }
}

dependencies {
    listOf(
        "kspAndroid",
        "kspJvm",
        "kspIosArm64",
        "kspIosSimulatorArm64",
    ).forEach { add(it, libs.room.compiler) }
}

room3 {
    schemaDirectory("$projectDir/schemas")
}
