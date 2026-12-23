package dev.recto.io

import dev.recto.data.DataPlatform
import dev.recto.data.desktop

actual fun testPlatform(): DataPlatform = DataPlatform.desktop()
