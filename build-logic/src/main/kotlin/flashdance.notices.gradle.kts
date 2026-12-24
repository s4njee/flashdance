import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult

/** Holds the libraries that ship to the list of notices that Flashdance shows. */
abstract class CheckNotices : DefaultTask() {
    @get:Input
    abstract val libraries: SetProperty<String>

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val notices: RegularFileProperty

    @TaskAction
    fun check() {
        val named =
            notices
                .get()
                .asFile
                .readLines()
                .filter { it.startsWith("  ") }
                .flatMap {
                    it
                        .split(" | ")
                        .getOrNull(2)
                        ?.split(" ")
                        .orEmpty()
                }
        val missing = libraries.get().filter { library -> named.none { library.startsWith(it) } }
        if (missing.isNotEmpty()) {
            throw GradleException("Not in ${notices.get().asFile}: ${missing.sorted().joinToString()}")
        }
    }
}

fun shipped(root: ResolvedComponentResult): Set<String> {
    val seen = linkedSetOf(root)
    val waiting = ArrayDeque(seen)
    while (waiting.isNotEmpty()) {
        waiting
            .removeFirst()
            .dependencies
            .filterIsInstance<ResolvedDependencyResult>()
            .map { it.selected }
            .filter { seen.add(it) }
            .forEach { waiting.add(it) }
    }
    return seen.mapNotNull { (it.id as? ModuleComponentIdentifier)?.moduleIdentifier?.toString() }.toSet()
}

/** What this module puts on people's devices. */
val classpath =
    when (project.name) {
        "android" -> "releaseRuntimeClasspath"
        "desktop" -> "runtimeClasspath"
        else -> "iosArm64CompileKlibraries"
    }

val checkNotices =
    tasks.register<CheckNotices>("checkNotices") {
        group = "verification"
        description = "Fails when a library that ships is not among Flashdance's notices."
        libraries.set(
            configurations.named(classpath).flatMap { it.incoming.resolutionResult.rootComponent.map(::shipped) },
        )
        notices.set(
            rootProject.layout.projectDirectory.file(
                "shared/ui/src/commonMain/composeResources/files/notices/index.txt",
            ),
        )
    }

tasks.named("check") { dependsOn(checkNotices) }
