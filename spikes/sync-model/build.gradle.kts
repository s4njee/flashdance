plugins {
    id("recto.jvm-app")
    application
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass = "dev.recto.spike.sync.MainKt"
}

dependencies {
    testImplementation(kotlin("test"))
}
