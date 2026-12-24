plugins {
    id("flashdance.kmp-library")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.shared.data)
            implementation(libs.coroutines.core)
            implementation(libs.ktor.client.core)
            implementation(libs.serialization.json)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
        }
        jvmMain.dependencies {
            implementation(libs.ktor.client.okhttp)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        commonTest {
            kotlin.srcDir("../core/src/testFixtures/kotlin")
            dependencies {
                implementation(libs.coroutines.test)
            }
        }
    }
}

// `./gradlew :shared:sync:jvmTest --tests "*ManyRunsTest*" -Psimulations=1000000`, and WebDavServersTest
// with -Pwebdav=<address>,<user>,<password>: see AGENTS.md.
tasks.withType<Test>().configureEach {
    systemProperty("flashdance.simulations", providers.gradleProperty("simulations").getOrElse("3000"))
    systemProperty("flashdance.webdav", providers.gradleProperty("webdav").getOrElse(""))
    systemProperty("flashdance.soak", providers.gradleProperty("soak").getOrElse(""))
    testLogging.showStandardStreams = providers.gradleProperty("soak").isPresent
}
