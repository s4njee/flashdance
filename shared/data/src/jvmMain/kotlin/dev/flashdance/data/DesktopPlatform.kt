package dev.flashdance.data

import androidx.room3.Room
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import java.io.File

fun DataPlatform.Companion.desktop() =
    DataPlatform(FileSystem.SYSTEM, { Room.databaseBuilder<FlashdanceDatabase>(it.toString()) }, machine())

/** Linux names each installation of the system. Elsewhere the computer's name has to do. */
private fun machine(): String? {
    val id = listOf("/etc/machine-id", "/var/lib/dbus/machine-id").map(::File).find { it.canRead() }
    return id?.readText()?.trim()?.takeIf { it.isNotEmpty() }
        ?: System.getenv("COMPUTERNAME")
        ?: System.getenv("HOSTNAME")
}

/** Where each desktop system wants an application's data. */
fun DataFolder.Companion.desktop(
    system: String = System.getProperty("os.name"),
    home: String = System.getProperty("user.home"),
    environment: (String) -> String? = System::getenv,
): DataFolder = place(system, home, environment, "Flashdance")

/** The same place from when this app was called Recto. */
fun DataFolder.Companion.formerDesktop(
    system: String = System.getProperty("os.name"),
    home: String = System.getProperty("user.home"),
    environment: (String) -> String? = System::getenv,
): DataFolder = place(system, home, environment, "Recto")

private fun place(
    system: String,
    home: String,
    environment: (String) -> String?,
    name: String,
): DataFolder {
    fun absolute(variable: String): Path? =
        environment(variable)?.takeIf { it.isNotBlank() }?.toPath()?.takeIf { it.isAbsolute }
    val user = home.toPath()
    return DataFolder(
        when {
            system.startsWith("Mac") -> user / "Library" / "Application Support" / name
            system.startsWith("Windows") -> (absolute("APPDATA") ?: (user / "AppData" / "Roaming")) / name
            // The specification says to ignore a relative path.
            else -> (absolute("XDG_DATA_HOME") ?: (user / ".local" / "share")) / name.lowercase()
        },
    )
}
