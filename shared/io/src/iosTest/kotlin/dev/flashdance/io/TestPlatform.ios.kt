package dev.flashdance.io

import dev.flashdance.data.DataPlatform
import dev.flashdance.data.ios

actual fun testPlatform(): DataPlatform = DataPlatform.ios()
