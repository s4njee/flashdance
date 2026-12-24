package dev.flashdance.data

import androidx.test.platform.app.InstrumentationRegistry

actual fun testPlatform(): DataPlatform =
    DataPlatform.android(InstrumentationRegistry.getInstrumentation().targetContext)
