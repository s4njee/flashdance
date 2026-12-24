package dev.flashdance.desktop

import java.awt.desktop.AppReopenedListener
import java.awt.desktop.SystemSleepEvent
import java.awt.desktop.SystemSleepListener
import java.io.File
import javax.swing.JMenuBar
import java.awt.Desktop as JavaDesktop

/** What macOS asks of an app from outside its window: its own menu, the Dock, the Finder and sleep. */
internal class MacApp(
    private val onSettings: () -> Unit,
    /** The Dock's icon was clicked, perhaps while no window is open. */
    private val onReopen: () -> Unit,
    private val onFile: (File) -> Unit,
    private val onQuit: () -> Unit,
    private val onSleep: () -> Unit,
    private val onWake: () -> Unit,
) {
    private val desktop = JavaDesktop.getDesktop()
    private val reopened = AppReopenedListener { onReopen() }
    private val sleeping =
        object : SystemSleepListener {
            override fun systemAboutToSleep(event: SystemSleepEvent) = onSleep()

            override fun systemAwoke(event: SystemSleepEvent) = onWake()
        }

    /**
     * Files that Flashdance was started with have waited for this. [menus] are for while no window of
     * Flashdance's is active, and have to be others than the window's, which would make room for them inside
     * it.
     */
    fun follow(menus: JMenuBar) {
        desktop.setDefaultMenuBar(menus)
        desktop.setPreferencesHandler { onSettings() }
        desktop.setOpenFileHandler { event -> event.files.forEach(onFile) }
        desktop.setQuitHandler { _, answer ->
            // Flashdance ends by itself, when what was typed is safe. Answering yes would end it on the spot.
            answer.cancelQuit()
            onQuit()
        }
        desktop.addAppEventListener(reopened)
        desktop.addAppEventListener(sleeping)
    }

    fun leave() {
        desktop.setPreferencesHandler(null)
        desktop.setOpenFileHandler(null)
        desktop.setQuitHandler(null)
        desktop.removeAppEventListener(reopened)
        desktop.removeAppEventListener(sleeping)
    }
}
