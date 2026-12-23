import org.jlleitschuh.gradle.ktlint.tasks.BaseKtLintCheckTask

plugins {
    id("org.jlleitschuh.gradle.ktlint")
}

// Generated sources (Compose resources, Room) are not ours to style.
tasks.withType<BaseKtLintCheckTask>().configureEach {
    val buildDir = layout.buildDirectory.get().asFile.toPath()
    exclude { it.file.toPath().startsWith(buildDir) }
}
