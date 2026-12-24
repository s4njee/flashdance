package dev.flashdance.ui.media

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.IntSize
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface

internal actual fun decodePicture(
    content: ByteArray,
    most: IntSize,
): ImageBitmap? =
    Image.makeFromEncoded(content).use { image ->
        val (width, height) = fitted(image.width, image.height, most)
        Surface.makeRasterN32Premul(width, height).use { surface ->
            surface.canvas.drawImageRect(
                image,
                Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
                Rect.makeWH(width.toFloat(), height.toFloat()),
                SamplingMode.MITCHELL,
                null,
                true,
            )
            surface.makeImageSnapshot().toComposeImageBitmap()
        }
    }
