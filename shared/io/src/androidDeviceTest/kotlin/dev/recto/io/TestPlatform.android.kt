package dev.recto.io

import androidx.test.platform.app.InstrumentationRegistry
import dev.recto.data.DataPlatform
import dev.recto.data.android

actual fun testPlatform(): DataPlatform =
    DataPlatform.android(InstrumentationRegistry.getInstrumentation().targetContext)
