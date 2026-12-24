package dev.flashdance.sync

import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class DesktopSecretsTest {
    private val folder = createTempDirectory("flashdance-secrets").toFile()
    private val file = File(folder, "sync")

    @AfterTest
    fun clean() {
        folder.deleteRecursively()
    }

    @Test
    fun aKeyringKeepsIt() =
        runBlocking {
            var kept: String? = null
            val secrets =
                DesktopSecrets(file, "linux") { command, input ->
                    assertFalse(command.any { "pass word" in it }, "others can read arguments")
                    when (command[1]) {
                        "store" -> "".also { kept = input }
                        "clear" -> "".also { kept = null }
                        else -> kept
                    }
                }
            assertNull(secrets.get())
            secrets.put("pass word")
            assertEquals("pass word", secrets.get())
            assertFalse(file.exists())
            secrets.remove()
            assertNull(secrets.get())
        }

    /** As `security` does: what it is told on its input, and in digits what is not plain. */
    @Test
    fun aMacsKeychainKeepsAnyPassword() =
        runBlocking {
            var kept: String? = null
            val secrets =
                DesktopSecrets(file, "mac os x") { command, input ->
                    when (command[1]) {
                        "-i" -> "".also { kept = input.trim().substringAfter("-w ") }
                        "delete-generic-password" -> "".also { kept = null }
                        else ->
                            kept?.let { word ->
                                val isPlain = word.all { it in ' '..'~' }
                                (if (isPlain) word else word.encodeToByteArray().toHexString()) + "\n"
                            }
                    }
                }
            for (password in listOf("simple", "pass word", "\"quoted\" \\ 'too' ${'$'}x", "über 川")) {
                secrets.put(password)
                assertEquals(password, secrets.get())
                assertFalse(file.exists())
            }
            secrets.remove()
            assertNull(secrets.get())
        }

    /** What the keyring made something else of is not taken for the password. */
    @Test
    fun aKeyringThatChangesItIsNotUsed() =
        runBlocking {
            var kept: String? = null
            val secrets =
                DesktopSecrets(file, "linux") { command, input ->
                    when (command[1]) {
                        "store" -> "".also { kept = input.uppercase() }
                        "clear" -> "".also { kept = null }
                        else -> kept
                    }
                }
            secrets.put("word")
            assertEquals("word", secrets.get())
        }

    @Test
    fun withoutAKeyringItIsInAFileForTheOwnerAlone() =
        runBlocking {
            val secrets = DesktopSecrets(file, "linux") { _, _ -> null }
            secrets.put("first")
            secrets.put("second")
            assertEquals("second", secrets.get())
            assertEquals(
                setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
                Files.getPosixFilePermissions(file.toPath()),
            )
            assertEquals(1, folder.list()!!.size)
            secrets.remove()
            assertNull(secrets.get())
        }

    /** Of the app from when it was called Recto. Reading it leaves it there. */
    @Test
    fun theFormerEntryHasItsOldName() =
        runBlocking {
            val entries = mutableMapOf("dev.recto.sync" to "old word")
            val run = { command: List<String>, input: String ->
                val service = command.last()
                when (command[1]) {
                    "store" -> "".also { entries[service] = input }
                    "clear" -> "".also { entries -= service }
                    else -> entries[service]
                }
            }
            val now = DesktopSecrets(file, "linux", run = run)
            assertNull(now.get())
            now.put(DesktopSecrets.former(File(folder, "old"), "linux", run).get()!!)
            assertEquals("old word", now.get())
            now.remove()
            assertNull(now.get())
            assertEquals("old word", DesktopSecrets.former(File(folder, "old"), "linux", run).get())
        }
}
