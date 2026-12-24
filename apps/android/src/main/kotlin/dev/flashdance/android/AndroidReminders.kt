package dev.flashdance.android

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import dev.flashdance.core.Wording
import dev.flashdance.ui.app.Reminders
import kotlinx.coroutines.CompletableDeferred
import kotlin.time.Instant

/**
 * The daily reminder as an alarm. When it goes off, [ReminderReceiver] counts the cards and sets the next
 * one.
 *
 * An exact alarm needs a permission that is meant for clocks and calendars. Without it there are two kinds,
 * and each day gets one of both: one that comes within minutes, but not while the device is in deep sleep,
 * and one that comes even then, but up to an hour late. The first to go off moves both to the next day.
 */
class AndroidReminders(
    private val context: Context,
) : Reminders {
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val alarms = context.getSystemService(AlarmManager::class.java)

    init {
        val name = context.getString(R.string.reminder_channel)
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, name, NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    override suspend fun isAllowed(): Boolean =
        notifications.areNotificationsEnabled() &&
            notifications.getNotificationChannel(CHANNEL).importance != NotificationManager.IMPORTANCE_NONE

    /** Shows the system's question. Only an activity can, so it is set by the one on the screen. */
    var asker: ((String) -> Unit)? = null
    private var answer: CompletableDeferred<Boolean>? = null

    override suspend fun ask(): Boolean {
        val ask = asker
        if (ask != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val coming = CompletableDeferred<Boolean>()
            answer?.complete(false)
            answer = coming
            ask(Manifest.permission.POST_NOTIFICATIONS)
            coming.await()
        }
        return isAllowed()
    }

    fun answered(allowed: Boolean) {
        answer?.complete(allowed)
        answer = null
    }

    override fun openSystemSettings() =
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )

    override suspend fun plan(
        moments: List<Instant>,
        outlook: suspend () -> List<Int>,
    ) {
        val next = moments.firstOrNull()?.toEpochMilliseconds()
        val prompt = alarm(0)
        val evenAsleep = alarm(1)
        if (next == null) {
            alarms.cancel(prompt)
            alarms.cancel(evenAsleep)
        } else {
            alarms.setWindow(AlarmManager.RTC_WAKEUP, next, WINDOW, prompt)
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, evenAsleep)
        }
    }

    private fun alarm(number: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            number,
            Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.REMIND),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    suspend fun show(cards: Int) {
        if (cards == 0 || !isAllowed()) return
        val study =
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java)
                    .setAction(MainActivity.STUDY)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        notifications.notify(
            NOTIFICATION,
            Notification
                .Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_reminder)
                .setContentTitle(Wording.headline(cards))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(study)
                .setAutoCancel(true)
                // Should both alarms go off together.
                .setOnlyAlertOnce(true)
                .build(),
        )
    }

    /** What it says is no longer news once the app is open. */
    fun clear() = notifications.cancel(NOTIFICATION)

    private companion object {
        const val CHANNEL = "reminder"
        const val NOTIFICATION = 1

        /** Ten minutes, in milliseconds: the shortest that Android grants. */
        const val WINDOW = 10 * 60 * 1000L
    }
}
