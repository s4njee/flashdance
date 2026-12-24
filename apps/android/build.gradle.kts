import com.android.build.api.artifact.SingleArtifact
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("flashdance.android-app")
    id("flashdance.notices")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.flashdance.android"
    compileSdk {
        version =
            release(
                libs.versions.androidCompileSdk
                    .get()
                    .toInt(),
            ) {
                minorApiLevel =
                    libs.versions.androidCompileSdkMinor
                        .get()
                        .toInt()
            }
    }
    defaultConfig {
        applicationId = "dev.flashdance.app"
        minSdk =
            libs.versions.androidMinSdk
                .get()
                .toInt()
        targetSdk =
            libs.versions.androidTargetSdk
                .get()
                .toInt()
        versionCode = 1
        versionName = libs.versions.flashdance.get()
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "rules.pro")
        }
    }
    compileOptions {
        targetCompatibility = JavaVersion.toVersion(libs.versions.jvmTarget.get())
        sourceCompatibility = JavaVersion.toVersion(libs.versions.jvmTarget.get())
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.fromTarget(libs.versions.jvmTarget.get())
        allWarningsAsErrors = true
    }
}

dependencies {
    implementation(projects.shared.data)
    implementation(projects.shared.ui)
    implementation(libs.activity.compose)
    implementation(libs.coroutines.core)
}

/**
 * Android's cloud backup would send the cards to Google, and Settings says that Flashdance does not do that.
 */
abstract class CheckNoCloudBackup : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifest: RegularFileProperty

    @TaskAction
    fun check() {
        val text = manifest.get().asFile.readText()
        check("android:allowBackup=\"false\"" in text) { "The manifest has to say allowBackup=\"false\"" }
    }
}

androidComponents {
    onVariants { variant ->
        val name = variant.name.replaceFirstChar(Char::uppercase)
        val noCloudBackup =
            tasks.register<CheckNoCloudBackup>("check${name}NoCloudBackup") {
                manifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
            }
        tasks.named("check") { dependsOn(noCloudBackup) }
    }
}
