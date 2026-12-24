plugins {
    id("flashdance.jvm-app")
    application
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass = "dev.flashdance.spike.sync.MainKt"
}

dependencies {
    testImplementation(kotlin("test"))
}
