package dev.flashdance.data

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import androidx.room3.Room
import okio.FileSystem
import okio.Path.Companion.toOkioPath

@SuppressLint("HardwareIds")
fun DataPlatform.Companion.android(context: Context) =
    DataPlatform(
        FileSystem.SYSTEM,
        { Room.databaseBuilder<FlashdanceDatabase>(context.applicationContext, it.toString()) },
        // Android gives each app its own on each device. It is only compared, and never leaves the device.
        machine = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID),
    )

/** The app's private database directory. */
fun DataFolder.Companion.android(context: Context) =
    DataFolder(context.getDatabasePath("flashdance.db").parentFile!!.toOkioPath())
