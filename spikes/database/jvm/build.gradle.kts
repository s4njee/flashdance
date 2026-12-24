plugins {
    id("flashdance.jvm-app")
    application
}

kotlin {
    jvmToolchain(21)
}

sourceSets {
    main { kotlin.srcDir("../bench/kotlin") }
}

application {
    mainClass = "dev.flashdance.spike.database.MainKt"
}

dependencies {
    implementation(projects.shared.data)
    implementation(libs.coroutines.core)
}
