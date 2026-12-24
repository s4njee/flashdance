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

/** Gradle's own way to unpack something in a task whose configuration it keeps. */
interface Unpacks {
    @get:Inject
    val archives: ArchiveOperations
}

/**
 * AndroidX stopped building SQLite for Macs with an Intel chip after 2.6.2. That one has the same SQLite, 3.50.1,
 * and the same native functions as 2.7.1, so there its library stands in, and nothing else of it. When SQLite
 * moves on, the storage tests on such a Mac in CI say whether it still fits.
 */
val intelMac =
    System.getProperty("os.name").startsWith("Mac") &&
        System.getProperty("os.arch") in listOf("x86_64", "amd64")
if (intelMac) {
    val older = configurations.detachedConfiguration(dependencies.create(libs.sqlite.intelMac.get()))
    older.isTransitive = false
    val archives = objects.newInstance<Unpacks>().archives
    val library =
        tasks.register<Jar>("sqliteForIntelMac") {
            archiveFileName = "sqlite-osx-x64.jar"
            destinationDirectory = layout.buildDirectory.dir("intel-mac")
            from(
                older.elements.map { jars ->
                    jars.map { archives.zipTree(it) }
                },
            ) { include("natives/osx_x64/*") }
        }
    kotlin.sourceSets.getByName("jvmMain").dependencies { runtimeOnly(files(library)) }
}

room3 {
    schemaDirectory("$projectDir/schemas")
}
