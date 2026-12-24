package dev.flashdance.ui

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import platform.BackgroundTasks.BGAppRefreshTaskRequest
import platform.BackgroundTasks.BGTask
import platform.BackgroundTasks.BGTaskScheduler
import platform.darwin.dispatch_get_main_queue

/**
 * A second chance for what the half minute after leaving was too short for: iOS starts Flashdance once more,
 * at a time it chooses, if it does at all. The simulator refuses to plan it, so it can only be tried on a
 * device.
 *
 * [sync] is true when nothing is left to send.
 */
internal class IosRefresh(
    private val sync: suspend () -> Boolean,
) {
    private val scheduler = BGTaskScheduler.sharedScheduler

    /** iOS takes this only while the app starts. */
    fun register() {
        scheduler.registerForTaskWithIdentifier(ID, usingQueue = dispatch_get_main_queue()) { it?.let(::run) }
    }

    /** Again replaces what was planned before. */
    @OptIn(ExperimentalForeignApi::class)
    fun plan() {
        // Refused in the simulator, and when the person has turned this off for Flashdance: then opening it
        // sends.
        scheduler.submitTaskRequest(BGAppRefreshTaskRequest(ID), error = null)
    }

    fun cancel() = scheduler.cancelTaskRequestWithIdentifier(ID)

    private fun run(task: BGTask) {
        plan()
        val work =
            MainScope().launch {
                val isDone = sync()
                if (isDone) cancel()
                task.setTaskCompletedWithSuccess(isDone)
            }
        task.expirationHandler = {
            work.cancel()
            task.setTaskCompletedWithSuccess(false)
        }
    }

    private companion object {
        /** Also in Info.plist. */
        const val ID = "dev.flashdance.app.sync"
    }
}
