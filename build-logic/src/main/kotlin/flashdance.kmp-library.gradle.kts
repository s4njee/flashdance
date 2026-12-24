import org.jetbrains.kotlin.gradle.dsl.JvmTarget

/** A shared module: Android, iOS and the JVM desktop, with the same compiler rules everywhere. */
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("flashdance.lint")
}

// The generated `libs` accessor is not visible to precompiled script plugins.
val catalog = extensions.getByType<VersionCatalogsExtension>().named("libs")

fun pinned(name: String) = catalog.findVersion(name).get().requiredVersion

val jvm = JvmTarget.fromTarget(pinned("jvmTarget"))

kotlin {
    android {
        namespace = "dev.flashdance." + project.name.replace("-", "")
        compileSdk {
            version =
                release(pinned("androidCompileSdk").toInt()) {
                    minorApiLevel = pinned("androidCompileSdkMinor").toInt()
                }
        }
        minSdk = pinned("androidMinSdk").toInt()
        if (project.name in setOf("data", "io")) {
            // SQLite is a native library built for Android, so these tests need a device or an emulator:
            // `./gradlew :shared:data:connectedAndroidDeviceTest`, and the same for `io`. CI has none, so
            // there Gradle fetches and starts an emulator itself: `pixelAndroidDeviceTest`.
            withDeviceTestBuilder { sourceSetTreeName = "test" }.configure {
                instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
                managedDevices.localDevices.create("pixel") {
                    device = "Pixel 6"
                    apiLevel = 34
                    systemImageSource = "aosp-atd"
                }
            }
        } else {
            withHostTest {}
        }
        compilerOptions { jvmTarget.set(jvm) }
    }
    jvm {
        compilerOptions { jvmTarget.set(jvm) }
    }
    iosArm64()
    iosSimulatorArm64()

    compilerOptions {
        allWarningsAsErrors.set(true)
        freeCompilerArgs.add("-Xexpect-actual-classes")
        optIn.add("kotlin.uuid.ExperimentalUuidApi")
    }

    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// Some tests compare the code with the checked-in design.
tasks.withType<Test>().configureEach {
    systemProperty("flashdance.root", rootDir.path)
    inputs.dir(rootDir.resolve("design")).withPathSensitivity(PathSensitivity.RELATIVE)
}
