plugins {
    id("flashdance.android-app")
}

android {
    namespace = "dev.flashdance.spike.database"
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
        applicationId = "dev.flashdance.spike.database"
        minSdk =
            libs.versions.androidMinSdk
                .get()
                .toInt()
        targetSdk =
            libs.versions.androidTargetSdk
                .get()
                .toInt()
    }
    sourceSets["main"].kotlin.directories += "../bench/kotlin"
}

dependencies {
    implementation(projects.shared.data)
    implementation(libs.coroutines.core)
}
