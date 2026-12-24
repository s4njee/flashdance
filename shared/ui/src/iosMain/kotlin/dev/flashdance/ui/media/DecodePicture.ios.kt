package dev.flashdance.ui.media

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import platform.CoreFoundation.CFDataCreate
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRef
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGColorSpaceCreateWithName
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextDrawImage
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.kCGBitmapByteOrder32Big
import platform.CoreGraphics.kCGColorSpaceSRGB
import platform.Foundation.CFBridgingRetain
import platform.ImageIO.CGImageSourceCreateThumbnailAtIndex
import platform.ImageIO.CGImageSourceCreateWithData
import platform.ImageIO.kCGImageSourceCreateThumbnailFromImageAlways
import platform.ImageIO.kCGImageSourceCreateThumbnailWithTransform
import platform.ImageIO.kCGImageSourceThumbnailMaxPixelSize

private const val PIXEL = 4

/** iOS unpacks it at about the size wanted, so that a photo never fills the memory at its own. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal actual fun decodePicture(
    content: ByteArray,
    most: IntSize,
): ImageBitmap? {
    if (content.isEmpty()) return null
    val held = mutableListOf<CFTypeRef>()

    fun <T : CFTypeRef> T.holding() = also { held += it }
    try {
        val data =
            content
                .usePinned { CFDataCreate(null, it.addressOf(0).reinterpret(), content.size.toLong()) }
                ?.holding() ?: return null
        val source = CGImageSourceCreateWithData(data, null)?.holding() ?: return null
        val options =
            mapOf<Any?, Any?>(
                key(kCGImageSourceCreateThumbnailFromImageAlways) to true,
                key(kCGImageSourceCreateThumbnailWithTransform) to true,
                key(kCGImageSourceThumbnailMaxPixelSize) to maxOf(most.width, most.height),
            )

        @Suppress("UNCHECKED_CAST")
        val dictionary = CFBridgingRetain(options)?.holding() as platform.CoreFoundation.CFDictionaryRef?
        val image = CGImageSourceCreateThumbnailAtIndex(source, 0u, dictionary) ?: return null
        try {
            val own = IntSize(CGImageGetWidth(image).toInt(), CGImageGetHeight(image).toInt())
            val (width, height) = fitted(own.width, own.height, most)
            val pixels = ByteArray(width * height * PIXEL)
            val colors = CGColorSpaceCreateWithName(kCGColorSpaceSRGB)
            pixels.usePinned {
                val canvas =
                    CGBitmapContextCreate(
                        it.addressOf(0),
                        width.toULong(),
                        height.toULong(),
                        8u,
                        (width * PIXEL).toULong(),
                        colors,
                        CGImageAlphaInfo.kCGImageAlphaPremultipliedLast.value or kCGBitmapByteOrder32Big,
                    )
                CGContextDrawImage(canvas, CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble()), image)
                CGContextRelease(canvas)
            }
            CGColorSpaceRelease(colors)
            val info = ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.PREMUL, ColorSpace.sRGB)
            val bitmap = Bitmap()
            if (!bitmap.installPixels(info, pixels, width * PIXEL)) return null
            return bitmap.apply { setImmutable() }.asComposeImageBitmap()
        } finally {
            CGImageRelease(image)
        }
    } finally {
        held.forEach { CFRelease(it) }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun key(name: platform.CoreFoundation.CFStringRef?): Any? =
    platform.Foundation.CFBridgingRelease(platform.CoreFoundation.CFRetain(name))
