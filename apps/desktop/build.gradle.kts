import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.ByteArrayOutputStream
import java.time.LocalDate

plugins {
    id("flashdance.jvm-app")
    id("flashdance.notices")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose.hot-reload")
}

val isMac = System.getProperty("os.name").startsWith("Mac")
val isWindows = System.getProperty("os.name").startsWith("Windows")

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
        mainClass = "dev.flashdance.desktop.MainKt"
        jvmArgs("-Dflashdance.version=${libs.versions.flashdance.get()}")
        // For PlasmaWindows.kt. The package named here exists in Java for Linux only.
        if (System.getProperty("os.name") == "Linux") {
            jvmArgs("--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED")
        }
        nativeDistributions {
            // The others are made below: a tarball, from which packaging/linux makes three packages, and a disk image.
            targetFormats(TargetFormat.Msi)
            packageName = "Flashdance"
            vendor = "Flashdance"
            copyright = "Copyright 2026 Sanjee Yogeswaran, MIT License"
            packageVersion = "1.0.0"
            linux {
                iconFile = file("icons/flashdance.png")
                menuGroup = "Education"
                appCategory = "education"
                shortcut = true
            }
            macOS {
                iconFile = file("icons/flashdance.icns")
                bundleID = "dev.flashdance.app"
                appCategory = "public.app-category.education"
                minimumSystemVersion = "11.0"
                infoPlist {
                    extraKeysRawXml =
                        rootProject.layout.projectDirectory
                            .file("packaging/macos/documents.plist.xml")
                            .asFile
                            .readText()
                }
            }
            windows {
                iconFile = file("icons/flashdance.ico")
                packageVersion = libs.versions.flashdance.get()
                // A newer one takes the place of an older one because of this. It never changes.
                upgradeUuid = "304569e9-d37a-4fd4-b24a-1d4aa7dcbbd7"
                // For whoever installs it, which needs no administrator.
                perUserInstall = true
                menu = true
                shortcut = true
            }
            // A Mac is told in its own words, above, and Linux in packaging/linux. Not .apkg: here Flashdance would
            // take Anki's files from Anki.
            if (isWindows) {
                fileAssociation("application/vnd.flashdance.archive", "flashdance", "Flashdance archive")
                fileAssociation("application/vnd.recto.archive", "recto", "Recto archive")
            }
            // The device's settings are written with it. Without it they are lost, and only in the package.
            modules("jdk.unsupported")
        }
    }
}

/**
 * Java starts sooner with the classes it needs laid out in files: its own, and Flashdance's (PERFORMANCE.md).
 * jpackage makes neither, and only the packaged Java can. Started as it is here, Java does not notice when a
 * jar is another one than the second file was made from. So that file is made with every package, and JLayer,
 * which anybody may replace, is never in it. Windows has not been tried.
 */
abstract class ShareClasses : DefaultTask() {
    @get:Internal
    abstract val app: DirectoryProperty

    @get:Input
    abstract val mac: Property<Boolean>

    @get:Inject
    abstract val runs: ExecOperations

    @TaskAction
    fun make() {
        val top = app.get().asFile
        val inside = if (mac.get()) top.resolve("Contents") else top.resolve("lib")
        val java = if (mac.get()) inside.resolve("runtime/Contents/Home") else inside.resolve("runtime")
        val program = if (mac.get()) inside.resolve("MacOS/Flashdance") else top.resolve("bin/Flashdance")
        val own = java.resolve("lib/server/classes.jsa")
        val ours = inside.resolve("app/flashdance.jsa")
        val settings = inside.resolve("app/Flashdance.cfg")
        listOf(own, ours).forEach { it.delete() }
        settings.writeText(settings.readLines().filter { it !in SETTINGS }.joinToString("\n", postfix = "\n"))
        start(program, "-Xshare:dump")
        check(own.exists()) { "Java has not made its class file" }
        start(program, "-XX:ArchiveClassesAtExit=$ours -Dflashdance.rehearsal=1 -Djava.awt.headless=true")
        check(ours.exists()) { "Java has not made Flashdance's class file" }
        check(
            "javazoom" !in ours.readText(Charsets.ISO_8859_1),
        ) { "JLayer's classes are in Flashdance's file" }
        // The last part of this file is what Java is started with.
        settings.appendText(SETTINGS.joinToString("\n", postfix = "\n"))
    }

    private fun start(
        program: File,
        options: String,
    ) {
        runs.exec {
            commandLine(program.path)
            environment("JAVA_TOOL_OPTIONS", options)
            standardOutput = ByteArrayOutputStream()
            errorOutput = standardOutput
        }
    }

    private companion object {
        val SETTINGS =
            listOf(
                "java-options=-XX:SharedArchiveFile=\$APPDIR/flashdance.jsa",
                "java-options=-Xlog:cds=off",
                "java-options=-Xlog:cds+dynamic=off",
            )
    }
}

val shareClasses =
    tasks.register<ShareClasses>("shareClasses") {
        val name = if (isMac) "Flashdance.app" else "Flashdance"
        app = layout.buildDirectory.dir("compose/binaries/main/app/$name")
        mac = name.endsWith(".app")
        // The one that is there may belong to another app: making the app again leaves none.
        outputs.upToDateWhen { false }
        mustRunAfter("createDistributable")
    }

if (isMac || System.getProperty("os.name") == "Linux") {
    // Whoever takes the app from its folder finds them there.
    tasks.matching { it.name == "createDistributable" }.configureEach { finalizedBy(shareClasses) }
    tasks
        .matching { it.name in listOf("linuxTarball", "macImage") }
        .configureEach { dependsOn(shareClasses) }
}

/** The app, its launcher entry and icons, and a script that puts them in their places. */
tasks.register<Tar>("linuxTarball") {
    description = "Packs the app for any Linux into build/linux."
    group = "compose desktop"
    val version = libs.versions.flashdance.get()
    val top = "flashdance-$version-linux-x64"
    val today = providers.gradleProperty("releaseDate").orElse(provider { LocalDate.now().toString() })
    dependsOn("createDistributable")
    archiveFileName = "$top.tar.gz"
    destinationDirectory = layout.buildDirectory.dir("linux")
    compression = Compression.GZIP
    // A Java that looks whether the jars are still the same goes by their times.
    isPreserveFileTimestamps = true
    // Without this nothing in it could be run.
    useFileSystemPermissions()
    into(top)
    from(layout.buildDirectory.dir("compose/binaries/main/app"))
    val packaging = rootProject.layout.projectDirectory.dir("packaging/linux")
    from(packaging) { include("install.sh") }
    from(rootProject.layout.projectDirectory.file("LICENSE"))
    into("share") {
        from(packaging) {
            include("dev.flashdance.app.*", "icons/*")
            val day = today.get()
            filesMatching("*.metainfo.xml") {
                filter { it.replace("@VERSION@", version).replace("@DATE@", day) }
            }
        }
    }
}

/**
 * The app in a disk image, with a link to the folder it belongs in. It is signed with no identity, which this
 * Mac's processor asks for and which other Macs do not trust: see packaging/macos/README.md.
 */
abstract class MacImage : DefaultTask() {
    @get:InputDirectory
    abstract val app: DirectoryProperty

    @get:Input
    abstract val version: Property<String>

    @get:OutputFile
    abstract val image: RegularFileProperty

    @get:Inject
    abstract val runs: ExecOperations

    @get:Inject
    abstract val files: FileSystemOperations

    @TaskAction
    fun make() {
        val top = temporaryDir.resolve("image")
        files.delete { delete(top) }
        top.mkdirs()
        val copy = top.resolve("Flashdance.app")
        // ditto keeps what a Mac knows of a file, links among them.
        run("ditto", app.get().asFile.path, copy.path)
        val plist = copy.resolve("Contents/Info.plist").path
        // Java's own tool refuses versions below 1.
        listOf("CFBundleShortVersionString", "CFBundleVersion").forEach {
            run("/usr/libexec/PlistBuddy", "-c", "Set :$it ${version.get()}", plist)
        }
        run("codesign", "--force", "--deep", "--sign", "-", copy.path)
        run("codesign", "--verify", "--deep", "--strict", copy.path)
        run("ln", "-s", "/Applications", top.resolve("Applications").path)
        val to = image.get().asFile
        to.delete()
        run(
            "hdiutil",
            "create",
            "-quiet",
            "-volname",
            "Flashdance",
            "-srcfolder",
            top.path,
            "-format",
            "UDZO",
            to.path,
        )
    }

    private fun run(vararg command: String) {
        runs.exec { commandLine(*command) }
    }
}

if (isMac) {
    val flashdance = libs.versions.flashdance.get()
    val kind = if (System.getProperty("os.arch") == "aarch64") "arm64" else "x64"
    tasks.register<MacImage>("macImage") {
        description = "Packs the app for Macs like this one into build/macos."
        group = "compose desktop"
        dependsOn("createDistributable")
        app = layout.buildDirectory.dir("compose/binaries/main/app/Flashdance.app")
        version = flashdance
        image = layout.buildDirectory.file("macos/flashdance-$flashdance-macos-$kind.dmg")
    }
}

if (isWindows) {
    val flashdance = libs.versions.flashdance.get()
    val folder = layout.buildDirectory.dir("windows")
    val name = "flashdance-$flashdance-windows-x64"
    tasks.register<Copy>("windowsInstaller") {
        description = "Makes an installer for Windows in build/windows."
        group = "compose desktop"
        from(tasks.named("packageMsi")) { include("*.msi") }
        rename { "$name.msi" }
        into(folder)
    }
    tasks.register<Zip>("windowsZip") {
        description = "Packs the app for Windows, to run without installing it, into build/windows."
        group = "compose desktop"
        dependsOn("createDistributable")
        from(layout.buildDirectory.dir("compose/binaries/main/app"))
        archiveFileName = "$name.zip"
        destinationDirectory = folder
    }
}
