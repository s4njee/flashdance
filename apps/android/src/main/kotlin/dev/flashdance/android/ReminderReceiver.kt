package dev.flashdance.android

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch

/**
 * Runs when the time for the reminder has come, and whenever Android has forgotten the alarm or its time
 * means another moment: after a restart, an update of Flashdance, or a change of the clock or the time zone.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val app = context.applicationContext as FlashdanceApplication
        val reminding = app.graph.reminding ?: return
        val work = goAsync()
        app.scope.launch {
            try {
                reminding.plan()
                if (intent.action == REMIND && !app.isOnScreen) app.reminders.show(reminding.count())
            } finally {
                work.finish()
            }
        }
    }

    companion object {
        const val REMIND = "dev.flashdance.REMIND"
    }
}
