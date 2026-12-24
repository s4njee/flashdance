rootProject.name = "flashdance"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

include(
    ":shared:core",
    ":shared:data",
    ":shared:sync",
    ":shared:io",
    ":shared:ui",
    ":apps:android",
    ":apps:desktop",
    ":spikes:anki-packages",
    ":spikes:database:android",
    ":spikes:database:jvm",
    ":spikes:long-lists",
    ":spikes:storage-probe",
    ":spikes:sync-model",
)
