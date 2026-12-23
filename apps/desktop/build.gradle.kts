import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.ByteArrayOutputStream
import java.time.LocalDate

plugins {
    id("recto.jvm-app")
    id("recto.notices")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose.hot-reload")
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.fromTarget(libs.versions.jvmTarget.get())
        allWarningsAsErrors = true
    }
}

java {
    targetCompatibility = JavaVersion.toVersion(libs.versions.jvmTarget.get())
    sourceCompatibility = JavaVersion.toVersion(libs.versions.jvmTarget.get())
}

dependencies {
    implementation(projects.shared.data)
    implementation(projects.shared.ui)
    implementation(libs.compose.foundation)
    implementation(libs.coroutines.swing)
    // Under the LGPL: it stays a jar of its own in the packages, which anybody can replace.
    implementation(libs.jlayer)
    testImplementation(kotlin("test"))
}

compose.desktop {
    application {
        mainClass = "dev.recto.desktop.MainKt"
        jvmArgs("-Drecto.version=${libs.versions.recto.get()}")
        // For PlasmaWindows.kt. The package named here exists in Java for Linux only.
        if (System.getProperty("os.name") == "Linux") {
            jvmArgs("--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED")
        }
        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Rpm, TargetFormat.Dmg, TargetFormat.Msi)
            packageName = "Recto"
            packageVersion = "1.0.0"
            linux {
                iconFile = file("icons/recto.png")
                menuGroup = "Education"
                appCategory = "education"
                shortcut = true
            }
            macOS {
                iconFile = file("icons/recto.icns")
                bundleID = "dev.recto.app"
            }
            windows { iconFile = file("icons/recto.ico") }
            fileAssociation("application/vnd.recto.archive", "recto", "Recto archive")
            fileAssociation("application/vnd.anki.apkg", "apkg", "Anki deck")
            // The device's settings are written with it. Without it they are lost, and only in the package.
            modules("jdk.unsupported")
        }
    }
}

/**
 * With its own classes laid out in a file, Java starts about 0.4 s sooner (PERFORMANCE.md). jpackage leaves that
 * file out, and only the packaged Java can make it. macOS would need it before signing, and Windows has not been tried.
 */
abstract class ShareClasses : DefaultTask() {
    @get:Internal
    abstract val app: DirectoryProperty

    @get:OutputFile
    val made = app.file("lib/runtime/lib/server/classes.jsa")

    @get:Inject
    abstract val runs: ExecOperations

    @TaskAction
    fun make() {
        val folder = app.get().asFile
        made.get().asFile.delete()
        runs.exec {
            commandLine(folder.resolve("bin/Recto").path)
            environment("JAVA_TOOL_OPTIONS", "-Xshare:dump")
            standardOutput = ByteArrayOutputStream()
            errorOutput = standardOutput
        }
        check(
            folder.resolve("lib/runtime/lib/server/classes.jsa").exists(),
        ) { "Java has not made its class file" }
    }
}

if (System.getProperty("os.name") == "Linux") {
    val shareClasses =
        tasks.register<ShareClasses>("shareClasses") {
            app = layout.buildDirectory.dir("compose/binaries/main/app/Recto")
            // The one that is there may belong to another app: making the app again leaves none.
            outputs.upToDateWhen { false }
        }
    // Whoever takes the app from its folder finds it there.
    tasks.matching { it.name == "createDistributable" }.configureEach { finalizedBy(shareClasses) }
    tasks
        .matching { it.name in listOf("packageDeb", "packageRpm", "linuxTarball") }
        .configureEach { dependsOn(shareClasses) }
    shareClasses.configure { mustRunAfter("createDistributable") }
}

/** The app, its launcher entry and icons, and a script that puts them in their places. */
tasks.register<Tar>("linuxTarball") {
    description = "Packs the app for any Linux into build/linux."
    group = "compose desktop"
    val version = libs.versions.recto.get()
    val top = "recto-$version-linux-x64"
    val today = providers.gradleProperty("releaseDate").orElse(provider { LocalDate.now().toString() })
    dependsOn("createDistributable")
    archiveFileName = "$top.tar.gz"
    destinationDirectory = layout.buildDirectory.dir("linux")
    compression = Compression.GZIP
    // Without this nothing in it could be run.
    useFileSystemPermissions()
    into(top)
    from(layout.buildDirectory.dir("compose/binaries/main/app"))
    val packaging = rootProject.layout.projectDirectory.dir("packaging/linux")
    from(packaging) { include("install.sh") }
    into("share") {
        from(packaging) {
            include("dev.recto.app.*", "icons/*")
            val day = today.get()
            filesMatching("*.metainfo.xml") {
                filter { it.replace("@VERSION@", version).replace("@DATE@", day) }
            }
        }
    }
}
