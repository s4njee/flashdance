package dev.recto.sync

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
    private val folder = createTempDirectory("recto-secrets").toFile()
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
}
