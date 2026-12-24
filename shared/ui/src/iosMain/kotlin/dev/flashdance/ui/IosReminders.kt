package dev.flashdance.ui

import dev.flashdance.core.Wording
import dev.flashdance.ui.app.Reminders
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitHour
import platform.Foundation.NSCalendarUnitMinute
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.NSURL
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenNotificationSettingsURLString
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNCalendarNotificationTrigger
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject
import kotlin.coroutines.resume
import kotlin.time.Instant

/**
 * The daily reminder on iOS, which does not run an app to count when the time has come. So the days ahead
 * are written now with what each will hold if nothing is studied before, and again whenever the app comes
 * or goes. Seconds are left out: the system goes by the minute.
 */
internal class IosReminders(
    private val onStudy: () -> Unit,
) : Reminders {
    private val center = UNUserNotificationCenter.currentNotificationCenter()

    /** The system holds on to it only weakly. */
    private val taps =
        object : NSObject(), UNUserNotificationCenterDelegateProtocol {
            override fun userNotificationCenter(
                center: UNUserNotificationCenter,
                didReceiveNotificationResponse: UNNotificationResponse,
                withCompletionHandler: () -> Unit,
            ) {
                onStudy()
                withCompletionHandler()
            }
        }

    init {
        center.delegate = taps
    }

    override suspend fun isAllowed(): Boolean =
        suspendCancellableCoroutine { waiting ->
            center.getNotificationSettingsWithCompletionHandler { settings ->
                val status = settings?.authorizationStatus
                waiting.resume(
                    status == UNAuthorizationStatusAuthorized || status == UNAuthorizationStatusProvisional,
                )
            }
        }

    /** After a first refusal the system answers by itself, without asking. */
    override suspend fun ask(): Boolean =
        suspendCancellableCoroutine { waiting ->
            center.requestAuthorizationWithOptions(
                UNAuthorizationOptionAlert or UNAuthorizationOptionSound,
            ) { allowed, _ -> waiting.resume(allowed) }
        }

    override fun openSystemSettings() {
        val url = NSURL.URLWithString(UIApplicationOpenNotificationSettingsURLString) ?: return
        UIApplication.sharedApplication.openURL(url, emptyMap<Any?, Any>(), null)
    }

    override suspend fun plan(
        moments: List<Instant>,
        outlook: suspend () -> List<Int>,
    ) {
        val counts = if (moments.isEmpty()) emptyList() else outlook()
        center.removeAllPendingNotificationRequests()
        center.removeAllDeliveredNotifications()
        moments.zip(counts).filter { (_, cards) -> cards > 0 }.forEach { (moment, cards) ->
            val content = UNMutableNotificationContent()
            content.setTitle(Wording.headline(cards))
            content.setSound(UNNotificationSound.defaultSound)
            val date = NSDate.dateWithTimeIntervalSince1970(moment.epochSeconds.toDouble())
            val parts = NSCalendar.currentCalendar.components(BY_THE_MINUTE, fromDate = date)
            val trigger = UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(parts, false)
            center.addNotificationRequest(
                UNNotificationRequest.requestWithIdentifier(moment.toString(), content, trigger),
                null,
            )
        }
    }

    private companion object {
        val BY_THE_MINUTE =
            NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay or
                NSCalendarUnitHour or NSCalendarUnitMinute
    }
}
