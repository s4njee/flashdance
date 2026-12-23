package dev.recto.android

import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.Build
import android.provider.Settings
import dev.recto.data.CollectionFiles
import dev.recto.data.DataFolder
import dev.recto.data.DataPlatform
import dev.recto.data.DeviceSettings
import dev.recto.data.android
import dev.recto.sync.AndroidSecrets
import dev.recto.ui.app.RectoGraph
import dev.recto.ui.app.RectoPlatform
import dev.recto.ui.app.Syncs
import dev.recto.ui.theme.Density
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Holds what must outlive an activity, which Android makes again whenever the screen changes. */
class RectoApplication : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val reminders by lazy { AndroidReminders(this) }
    val files by lazy { AndroidFiles(contentResolver) { graph.receive(it) } }

    /** Someone is looking at Recto, and needs no reminder. */
    var isOnScreen = false

    /** What the person called it, where Android tells. */
    private fun deviceName(): String =
        Settings.Global.getString(contentResolver, Settings.Global.DEVICE_NAME) ?: Build.MODEL

    val graph: RectoGraph by lazy {
        val folder = DataFolder.android(this)
        RectoGraph(
            files = CollectionFiles(DataPlatform.android(this), folder),
            device = DeviceSettings(folder),
            platform =
                RectoPlatform(
                    // Compose follows the system's animation scale by itself.
                    density = Density.TOUCH,
                    version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty(),
                    reminders = reminders,
                    files = files,
                    sounds = AndroidSounds(this),
                    syncs =
                        Syncs(
                            AndroidSecrets(this),
                            deviceName = deviceName(),
                            system = "Android",
                            onLeave = { SyncJob.plan(this) },
                            freeNetwork = freeNetwork(this),
                        ),
                    debug = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
                ),
            scope = scope,
        )
    }
}
