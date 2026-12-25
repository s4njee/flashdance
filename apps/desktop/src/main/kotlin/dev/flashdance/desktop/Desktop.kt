package dev.flashdance.desktop

import java.awt.GraphicsEnvironment
import java.awt.Image
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO

/** What Flashdance has to know about the desktop it runs on. */
internal object Desktop {
    private val system = System.getProperty("os.name").lowercase()
    val isMac = "mac" in system
    private val isWindows = "windows" in system

    /** As the person's other devices show it. */
    val name: String =
        if (isMac) {
            "macOS"
        } else if (isWindows) {
            "Windows"
        } else {
            "Linux"
        }

    /**
     * What the computer is called, for the person to change. The system knows it: Java would look it up in the
     * network too, and where nobody answers there, the window waited half a minute for that.
     */
    fun computerName(): String {
        val called =
            when {
                isMac -> ask("hostname")
                isWindows -> System.getenv("COMPUTERNAME")
                else -> LINUX_NAME.takeIf { it.canRead() }?.readText()
            }
        return called
            ?.trim()
            ?.substringBefore('.')
            ?.ifEmpty { null } ?: name
    }

    /** Not a package someone installed, or one that was asked to offer the debug menu. */
    val isDebug: Boolean =
        System.getProperty("jpackage.app-path") == null || System.getenv("FLASHDANCE_DEBUG") != null

    /** The person asked their desktop for less movement. Read once, at the start. */
    fun reducesMotion(): Boolean =
        when {
            isMac -> ask("defaults", "read", "com.apple.universalaccess", "reduceMotion") == "1"
            isWindows ->
                ask("reg", "query", "HKCU\\Control Panel\\Desktop\\WindowMetrics", "/v", "MinAnimate")
                    ?.endsWith("0") == true
            "KDE" in System.getenv("XDG_CURRENT_DESKTOP").orEmpty() ->
                KDE_CONFIG.any { ask(it, "--group", "KDE", "--key", "AnimationDurationFactor") == "0" }
            else -> ask("gsettings", "get", "org.gnome.desktop.interface", "enable-animations") == "false"
        }

    /**
     * How much larger everything has to be drawn than Java would. Read once, at the start.
     *
     * Plasma leaves it to X11 programs to follow the screen's scale and tells them the density of text for
     * it. Java 21 on Linux only knows whole scales, and only as GNOME tells them. On macOS and Windows it is
     * right.
     */
    fun enlargement(): Float {
        if (isMac || isWindows) return 1f
        val screen = GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice
        val done = screen.defaultConfiguration.defaultTransform.scaleX
        return enlargement(ask("xrdb", "-query").orEmpty(), done.toFloat())
    }

    /** [resources] is what X11 programs are told, [done] what Java enlarges by itself. */
    internal fun enlargement(
        resources: String,
        done: Float,
    ): Float {
        val line = resources.lineSequence().firstOrNull { it.startsWith("Xft.dpi:") } ?: return 1f
        val density = line.substringAfter(':').trim().toFloatOrNull() ?: return 1f
        return (density / USUAL_DENSITY / done).coerceIn(1f, LARGEST)
    }

    /** For the window. Its own sizes look sharper than one that the system shrinks. */
    fun icons(): List<Image> =
        ICON_SIZES.mapNotNull { size -> javaClass.getResource("/icon/$size.png")?.let(ImageIO::read) }

    private val LINUX_NAME = File("/proc/sys/kernel/hostname")
    private val ICON_SIZES = listOf(16, 32, 48, 128)
    private val KDE_CONFIG = listOf("kreadconfig6", "kreadconfig5")
    private const val USUAL_DENSITY = 96f
    private const val LARGEST = 4f
    private const val PATIENCE_MS = 500L

    /** What a command prints, or null when it is not there, fails or takes too long. */
    private fun ask(vararg command: String): String? =
        try {
            val process = ProcessBuilder(*command).redirectErrorStream(true).start()
            process.outputStream.close()
            if (process.waitFor(PATIENCE_MS, TimeUnit.MILLISECONDS)) {
                val text = process.inputReader().readText().trim()
                text.takeIf { process.exitValue() == 0 }
            } else {
                process.destroy()
                null
            }
        } catch (_: IOException) {
            null
        }
}
