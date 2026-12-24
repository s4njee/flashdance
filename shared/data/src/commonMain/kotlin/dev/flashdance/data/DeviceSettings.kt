package dev.flashdance.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.flashdance.core.Reminder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalTime
import kotlin.time.Instant

/** The four of the design. The names are written in people's settings. */
enum class AccentChoice { RED, BLUE, PURPLE, GREEN }

/** Where the desktop's window was, in its own units. Phones and tablets have none. */
data class WindowPlace(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val maximised: Boolean,
)

/** Where this device syncs. The password is not among it: see `Secrets` in shared/sync. */
data class SyncPlace(
    val address: String,
    val user: String,
    /** What the person calls this device. */
    val name: String,
    /** The collection all of their devices share. */
    val collection: String,
    val isPaused: Boolean,
    /** When it last went well; null when it has not yet. */
    val last: Instant?,
)

/** What belongs to this device and does not sync. */
class DeviceSettings internal constructor(
    private val store: DataStore<Preferences>,
) {
    constructor(folder: DataFolder) : this(
        PreferenceDataStoreFactory.createWithPath { folder.deviceSettings },
    )

    /** Settings that cannot be read are the defaults: they are not worth stopping the app for. */
    private fun <T> live(read: (Preferences) -> T): Flow<T> =
        store.data
            .catch { emit(emptyPreferences()) }
            .map(read)
            .distinctUntilChanged()

    private suspend fun change(edit: (MutablePreferences) -> Unit): Outcome<Unit> =
        attempt { store.edit { edit(it) } }.let {
            if (it is Outcome.Failure) it else Outcome.Success(Unit)
        }

    val accent: Flow<AccentChoice> =
        live { stored -> AccentChoice.entries.find { it.name == stored[ACCENT] } ?: AccentChoice.RED }

    suspend fun setAccent(accent: AccentChoice): Outcome<Unit> = change { it[ACCENT] = accent.name }

    /** The desktop's zoom, in per cent. Phones and tablets follow the system's text size instead. */
    val zoom: Flow<Int> = live { stored -> stored[ZOOM]?.takeIf { it in ZOOMS } ?: NO_ZOOM }

    suspend fun setZoom(percent: Int): Outcome<Unit> = change { it[ZOOM] = percent }

    /** Goes [steps] from what is stored and not from what is shown, which quick presses are ahead of. */
    suspend fun zoomBy(steps: Int): Outcome<Unit> =
        change {
            val at =
                ZOOMS.indexOf(it[ZOOM] ?: NO_ZOOM).takeIf { index -> index >= 0 } ?: ZOOMS.indexOf(NO_ZOOM)
            it[ZOOM] = ZOOMS[(at + steps).coerceIn(ZOOMS.indices)]
        }

    val reminder: Flow<Reminder> =
        live { stored ->
            val usual = Reminder()
            val minutes = stored[REMINDER_MINUTES]?.takeIf { it in 0 until DAY_MINUTES }
            Reminder(
                isOn = stored[REMINDER_ON] == true,
                time = minutes?.let { LocalTime(it / HOUR, it % HOUR) } ?: usual.time,
            )
        }

    suspend fun setReminder(reminder: Reminder): Outcome<Unit> =
        change {
            it[REMINDER_ON] = reminder.isOn
            it[REMINDER_MINUTES] = reminder.time.hour * HOUR + reminder.time.minute
        }

    /** Whether the sounds of a card play by themselves when it comes up. */
    val playsSounds: Flow<Boolean> = live { stored -> stored[PLAYS_SOUNDS] != false }

    suspend fun setPlaysSounds(isOn: Boolean): Outcome<Unit> = change { it[PLAYS_SOUNDS] = isOn }

    /** Whether pictures and sounds sync over a network that may cost something. */
    val mediaOnMobile: Flow<Boolean> = live { stored -> stored[MEDIA_ON_MOBILE] == true }

    suspend fun setMediaOnMobile(isOn: Boolean): Outcome<Unit> = change { it[MEDIA_ON_MOBILE] = isOn }

    /** Null until the window has been closed once. */
    val window: Flow<WindowPlace?> =
        live { stored ->
            val parts = stored[WINDOW]?.split(' ')?.map { it.toIntOrNull() }.orEmpty()
            val numbers = parts.filterNotNull()
            if (parts.size != WINDOW_PARTS || numbers.size != WINDOW_PARTS) {
                null
            } else {
                WindowPlace(numbers[0], numbers[1], numbers[2], numbers[3], maximised = numbers[4] == 1)
            }
        }

    suspend fun setWindow(place: WindowPlace): Outcome<Unit> =
        change {
            it[WINDOW] =
                with(place) { listOf(x, y, width, height, if (maximised) 1 else 0) }.joinToString(" ")
        }

    /** Null while the person has not chosen a place. */
    val sync: Flow<SyncPlace?> = live(::syncPlace)

    private fun syncPlace(stored: Preferences): SyncPlace? {
        return SyncPlace(
            address = stored[SYNC_ADDRESS] ?: return null,
            user = stored[SYNC_USER].orEmpty(),
            name = stored[SYNC_NAME].orEmpty(),
            collection = stored[SYNC_COLLECTION] ?: return null,
            isPaused = stored[SYNC_PAUSED] == true,
            last = stored[SYNC_LAST]?.let(Instant::fromEpochMilliseconds),
        )
    }

    suspend fun setSync(place: SyncPlace?): Outcome<Unit> = changeSync { place }

    /** Goes from what is stored, so two changes at once both hold. */
    suspend fun changeSync(change: (SyncPlace?) -> SyncPlace?): Outcome<Unit> =
        change { stored ->
            val place = change(syncPlace(stored))
            listOf(SYNC_ADDRESS, SYNC_USER, SYNC_NAME, SYNC_COLLECTION, SYNC_PAUSED, SYNC_LAST)
                .forEach { stored.remove(it) }
            if (place != null) {
                stored[SYNC_ADDRESS] = place.address
                stored[SYNC_USER] = place.user
                stored[SYNC_NAME] = place.name
                stored[SYNC_COLLECTION] = place.collection
                stored[SYNC_PAUSED] = place.isPaused
                place.last?.let { stored[SYNC_LAST] = it.toEpochMilliseconds() }
            }
        }

    companion object {
        const val NO_ZOOM = 100

        /** The steps zooming goes through, as browsers have them. */
        val ZOOMS = listOf(50, 67, 75, 80, 90, 100, 110, 125, 150, 175, 200)
        private const val WINDOW_PARTS = 5
        private val ACCENT = stringPreferencesKey("accent")
        private val ZOOM = intPreferencesKey("zoom")
        private const val HOUR = 60
        private const val DAY_MINUTES = 24 * HOUR
        private val REMINDER_ON = booleanPreferencesKey("reminder_on")
        private val REMINDER_MINUTES = intPreferencesKey("reminder_minutes")
        private val PLAYS_SOUNDS = booleanPreferencesKey("plays_sounds")
        private val MEDIA_ON_MOBILE = booleanPreferencesKey("media_on_mobile")
        private val WINDOW = stringPreferencesKey("window")
        private val SYNC_ADDRESS = stringPreferencesKey("sync_address")
        private val SYNC_USER = stringPreferencesKey("sync_user")
        private val SYNC_NAME = stringPreferencesKey("sync_name")
        private val SYNC_COLLECTION = stringPreferencesKey("sync_collection")
        private val SYNC_PAUSED = booleanPreferencesKey("sync_paused")
        private val SYNC_LAST = longPreferencesKey("sync_last")
    }
}
