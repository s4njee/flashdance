package dev.flashdance.desktop

import java.awt.Toolkit

/**
 * On Plasma's Wayland session, KWin draws the frame of an X11 window without putting the window inside
 * another one. Java 21 waits for that to happen and until then ignores every move and resize, so Flashdance
 * would keep the layout it opened with. `_JAVA_AWT_WM_NONREPARENTING=1` tells Java not to wait. It is read
 * from the environment, which a running program cannot change, so the field that holds it is set instead.
 *
 * Nothing to do on macOS and Windows, or on desktops that do put windows inside frames. Try without it
 * when Java is updated.
 */
internal object PlasmaWindows {
    fun isNeeded(environment: Map<String, String>): Boolean =
        environment["WAYLAND_DISPLAY"] != null &&
            "KDE" in environment["XDG_CURRENT_DESKTOP"].orEmpty() &&
            VARIABLE !in environment

    /** To be called before the first window. Needs `--add-opens` (`build.gradle.kts`). */
    fun follow() {
        if (!isNeeded(System.getenv())) return
        try {
            Toolkit.getDefaultToolkit()
            Class.forName("sun.awt.X11.XWM").getDeclaredField("awtWMNonReparenting").apply {
                isAccessible = true
                setInt(null, 1)
            }
        } catch (e: ReflectiveOperationException) {
            complain(e)
        } catch (e: RuntimeException) {
            complain(e)
        }
    }

    private fun complain(e: Exception) =
        System.err.println("Flashdance's window may not follow its size on this desktop: $e")

    private const val VARIABLE = "_JAVA_AWT_WM_NONREPARENTING"
}
