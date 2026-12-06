package app.efitmi.android.photo

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import kotlin.math.max
import kotlin.math.roundToInt

/** Reads a photo the person picked into an upright bitmap of a sensible size. */
object PhotoLoader {
    /**
     * Photos are shrunk so their longest side is at most this many pixels.
     *
     * A 12-megapixel photo costs about 48 MB as a bitmap and buys nothing: the
     * segmentation model looks at a 256x256 version of it anyway. Shrinking
     * does not change the measurement either, because each photo is scaled from
     * its own top-to-toe pixel height (see Silhouette), not from its size.
     */
    const val MAX_LONG_SIDE = 1024

    fun load(resolver: ContentResolver, uri: Uri): Bitmap {
        val source = ImageDecoder.createSource(resolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            // Software bitmap: ML Kit and our own pixel loops need to read the pixels.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longSide = max(info.size.width, info.size.height)
            if (longSide > MAX_LONG_SIDE) {
                val s = MAX_LONG_SIDE.toDouble() / longSide
                decoder.setTargetSize(
                    (info.size.width * s).roundToInt().coerceAtLeast(1),
                    (info.size.height * s).roundToInt().coerceAtLeast(1),
                )
            }
        }
    }
}
