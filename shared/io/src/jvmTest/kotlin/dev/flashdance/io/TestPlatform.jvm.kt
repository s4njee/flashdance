package dev.flashdance.io

import dev.flashdance.data.DataPlatform
import dev.flashdance.data.desktop

actual fun testPlatform(): DataPlatform = DataPlatform.desktop()
