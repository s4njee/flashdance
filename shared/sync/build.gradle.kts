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
    // Megabytes of sounds for WebDavServersTest, to see how a server does with many.
    val media = providers.gradleProperty("media")
    systemProperty("flashdance.media", media.getOrElse("12"))
    if (media.isPresent) maxHeapSize = "3g"
    // A test server's own certificate authority, as a Java key store: also for the processes that the tests start.
    providers.gradleProperty("trust").orNull?.let {
        val store = "-Djavax.net.ssl.trustStore=$it"
        environment("JAVA_TOOL_OPTIONS", "$store -Djavax.net.ssl.trustStorePassword=changeit")
    }
    testLogging.showStandardStreams = providers.gradleProperty("soak").isPresent
}
