plugins {
    id("flashdance.kmp-library")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.shared.data)
            implementation(projects.shared.sync)
            implementation(libs.coroutines.core)
            implementation(libs.sqlite.bundled)
            implementation(libs.zstd.okio)
            implementation(libs.serialization.json)
        }
        commonTest {
            kotlin.srcDir("../core/src/testFixtures/kotlin")
            kotlin.srcDir("src/testFixtures/kotlin")
            dependencies {
                implementation(libs.coroutines.test)
            }
        }
        getByName("androidDeviceTest").dependencies {
            implementation(libs.test.runner)
        }
    }
}

// `./gradlew :shared:io:jvmTest --tests "*RealPackageTest*" -Papkg=<file>`: see AGENTS.md.
// `*ManyDamagedTest*` takes -Pdamaged=<runs>.
tasks.withType<Test>().configureEach {
    systemProperty("flashdance.apkg", providers.gradleProperty("apkg").getOrElse(""))
    systemProperty("flashdance.damaged", providers.gradleProperty("damaged").getOrElse(""))
    testLogging.showStandardStreams = listOf("apkg", "damaged").any { providers.gradleProperty(it).isPresent }
}
