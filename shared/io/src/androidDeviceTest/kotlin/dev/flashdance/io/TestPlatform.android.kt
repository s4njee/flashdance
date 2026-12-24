package dev.flashdance.io

import androidx.test.platform.app.InstrumentationRegistry
import dev.flashdance.data.DataPlatform
import dev.flashdance.data.android

actual fun testPlatform(): DataPlatform =
    DataPlatform.android(InstrumentationRegistry.getInstrumentation().targetContext)
