package dev.flashdance.data

import dev.flashdance.core.Command
import org.junit.Assume.assumeFalse
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopFilesTest {
    private fun root(
        system: String,
        vararg variables: Pair<String, String>,
    ) = DataFolder.desktop(system, "/home/me", mapOf(*variables)::get).root.toString()

    @Test
    fun eachSystemHasItsPlace() {
        assertEquals("/home/me/.local/share/flashdance", root("Linux"))
        assertEquals("/data/flashdance", root("Linux", "XDG_DATA_HOME" to "/data"))
        assertEquals("/home/me/.local/share/flashdance", root("Linux", "XDG_DATA_HOME" to "data"))
        assertEquals("/home/me/Library/Application Support/Flashdance", root("Mac OS X"))
        assertEquals("""D:\Roaming\Flashdance""", root("Windows 11", "APPDATA" to """D:\Roaming"""))
    }

    @Test
    fun aFolderThatCannotBeWrittenIsReported() =
        storageTest {
            sample()
            close()
            val file = File(folder.collection.toString())
            // Windows lets anyone write in a folder that is marked as read-only.
            assumeFalse(System.getProperty("os.name").startsWith("Windows"))
            file.parentFile.listFiles()!!.forEach { it.setWritable(false) }
            file.parentFile.setWritable(false)
            try {
                val problem =
                    when (val opened = files.open()) {
                        is Outcome.Failure -> opened.problem
                        is Outcome.Success ->
                            (
                                opened.value.run(
                                    Command.CreateDeck("x"),
                                ) as Outcome.Failure
                            ).problem
                        is Outcome.No -> null
                    }
                assertEquals(Problem.READ_ONLY, problem)
            } finally {
                file.parentFile.setWritable(true)
                file.parentFile.listFiles()!!.forEach { it.setWritable(true) }
            }
            assertEquals("ok", open().integrity())
        }
}
