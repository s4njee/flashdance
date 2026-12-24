package dev.flashdance.ui.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import java.nio.ByteBuffer

internal actual fun decodePicture(
    content: ByteArray,
    most: IntSize,
): ImageBitmap? {
    val bitmap =
        if (Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.P
        ) {
            decoded(content, most)
        } else {
            older(content, most)
        }
    return bitmap?.asImageBitmap()
}

@androidx.annotation.RequiresApi(Build.VERSION_CODES.P)
private fun decoded(
    content: ByteArray,
    most: IntSize,
): Bitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(content))) { decoder, info, _ ->
        val (width, height) = fitted(info.size.width, info.size.height, most)
        decoder.setTargetSize(width, height)
        // Read back by tests, and small enough to do without the graphics memory.
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }

/** Halves the size as often as it can, and does not get below [most]. */
private fun older(
    content: ByteArray,
    most: IntSize,
): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(content, 0, content.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val target = fitted(bounds.outWidth, bounds.outHeight, most)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= target.width &&
        bounds.outHeight / (sample * 2) >= target.height
    ) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = BitmapFactory.decodeByteArray(content, 0, content.size, options) ?: return null
    val turn =
        when (ExifInterface(content.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
    val matrix = Matrix().apply { setRotate(turn) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}
