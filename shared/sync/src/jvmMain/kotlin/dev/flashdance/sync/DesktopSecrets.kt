package dev.flashdance.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions
import java.util.concurrent.TimeUnit
import kotlin.io.encoding.Base64

/**
 * The password in the desktop's keyring, through the command each system has for it: libsecret's on Linux
 * (GNOME Keyring, KWallet) and `security` on macOS. Where that is missing or refuses, and on Windows, it is
 * in a file that only the person's own account can read.
 */
class DesktopSecrets(
    private val file: File,
    private val system: String = System.getProperty("os.name").lowercase(),
    /** What the entry in the keyring is called. */
    private val service: String = SERVICE,
    private val run: (command: List<String>, input: String) -> String? = ::ask,
) : Secrets {
    private val attributes = listOf("application", service)
    private val isMac = "mac" in system
    private val isLinux = "linux" in system

    override suspend fun get(): String? =
        withContext(Dispatchers.IO) {
            val kept =
                when {
                    isLinux -> run(listOf("secret-tool", "lookup") + attributes, "")
                    isMac ->
                        run(listOf("security", "find-generic-password", "-s", service, "-w"), "")
                            ?.let(::decoded)
                    else -> null
                }
            (kept?.trimEnd('\n') ?: readFile())?.takeIf { it.isNotEmpty() }
        }

    override suspend fun put(secret: String) =
        withContext(Dispatchers.IO) {
            forget()
            // Neither sees the password among its arguments, which others on the machine can read.
            when {
                isLinux ->
                    tell(
                        listOf("secret-tool", "store", "--label=Flashdance sync") + attributes,
                        secret,
                    )
                isMac -> tell(listOf("security", "-i"), macCommand(secret))
            }
            if (get() != secret) {
                // Nothing half right may stay in the keyring, which is asked first.
                forget()
                writeFile(secret)
            }
        }

    /** Whether it worked is seen by asking for the password afterwards. */
    private fun tell(
        command: List<String>,
        input: String = "",
    ) {
        run(command, input).let {}
    }

    /** In Base64, since `security` gives back anything but plain letters as a row of digits. */
    private fun macCommand(secret: String) =
        "add-generic-password -U -a flashdance -s $service -w ${Base64.encode(secret.encodeToByteArray())}\n"

    private fun decoded(kept: String): String? =
        try {
            Base64.decode(kept.trim()).decodeToString()
        } catch (_: IllegalArgumentException) {
            null
        }

    override suspend fun remove() = withContext(Dispatchers.IO) { forget() }

    private fun forget() {
        when {
            isLinux -> tell(listOf("secret-tool", "clear") + attributes)
            isMac -> tell(listOf("security", "delete-generic-password", "-s", service))
        }
        file.delete()
    }

    private fun readFile(): String? =
        try {
            file.readText()
        } catch (_: IOException) {
            null
        }

    private fun writeFile(secret: String) {
        val folder = file.absoluteFile.parentFile.toPath()
        Files.createDirectories(folder)
        // Made for the owner alone from the start, and not afterwards.
        val isPosix = "posix" in folder.fileSystem.supportedFileAttributeViews()
        val owner = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"))
        val new =
            if (isPosix) {
                Files.createTempFile(
                    folder,
                    "s",
                    "",
                    owner,
                )
            } else {
                Files.createTempFile(folder, "s", "")
            }
        Files.writeString(new, secret)
        Files.move(new, file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    companion object {
        private const val SERVICE = "dev.flashdance.sync"

        /** The entry from when this app was called Recto, which had its [file] in another folder. */
        fun former(
            file: File,
            system: String = System.getProperty("os.name").lowercase(),
            run: (command: List<String>, input: String) -> String? = ::ask,
        ) = DesktopSecrets(file, system, service = "dev.recto.sync", run)
    }
}

private const val PATIENCE_S = 20L

/** What the command prints, or null when it is not there, fails, or waits too long for an answer. */
private fun ask(
    command: List<String>,
    input: String,
): String? =
    try {
        val process = ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        process.outputStream.use { it.write(input.encodeToByteArray()) }
        if (process.waitFor(PATIENCE_S, TimeUnit.SECONDS)) {
            process.inputStream
                .readBytes()
                .decodeToString()
                .takeIf { process.exitValue() == 0 }
        } else {
            process.destroy()
            null
        }
    } catch (_: IOException) {
        null
    }
