package dev.flashdance.android

import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.Build
import android.provider.Settings
import dev.flashdance.data.CollectionFiles
import dev.flashdance.data.DataFolder
import dev.flashdance.data.DataPlatform
import dev.flashdance.data.DeviceSettings
import dev.flashdance.data.android
import dev.flashdance.sync.AndroidSecrets
import dev.flashdance.ui.app.FlashdanceGraph
import dev.flashdance.ui.app.FlashdancePlatform
import dev.flashdance.ui.app.Syncs
import dev.flashdance.ui.theme.Density
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Holds what must outlive an activity, which Android makes again whenever the screen changes. */
class FlashdanceApplication : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val reminders by lazy { AndroidReminders(this) }
    val files by lazy { AndroidFiles(contentResolver) { graph.receive(it) } }

    /** Someone is looking at Flashdance, and needs no reminder. */
    var isOnScreen = false

    /** What the person called it, where Android tells. */
    private fun deviceName(): String =
        Settings.Global.getString(contentResolver, Settings.Global.DEVICE_NAME) ?: Build.MODEL

    val graph: FlashdanceGraph by lazy {
        val folder = DataFolder.android(this)
        FlashdanceGraph(
            files = CollectionFiles(DataPlatform.android(this), folder),
            device = DeviceSettings(folder),
            platform =
                FlashdancePlatform(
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
