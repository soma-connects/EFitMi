package app.efitmi.android.photo

import app.efitmi.core.Mask

/**
 * Tints the pixels the segmenter called "person", so the person can see what
 * the measurement will be based on.
 *
 * This is the main way to catch a bad cut-out: a missing arm, a shadow taken
 * for a leg, a photo that arrived sideways. If the red area is not the body,
 * the numbers will not be the body's either.
 *
 * [photo] is ARGB pixels (as from `Bitmap.getPixels`), row-major, [width] x
 * [height]. The mask may have a different size than the photo; each photo
 * pixel looks up the nearest mask pixel.
 */
fun tintPersonPixels(photo: IntArray, width: Int, height: Int, mask: Mask, tint: Int = RED): IntArray {
    require(photo.size == width * height) { "photo is ${width}x$height but holds ${photo.size} pixels" }
    val out = photo.copyOf()
    for (y in 0 until height) {
        val my = (y.toLong() * mask.height / height).toInt()
        for (x in 0 until width) {
            val mx = (x.toLong() * mask.width / width).toInt()
            if (mask[mx, my]) out[y * width + x] = blend(photo[y * width + x], tint)
        }
    }
    return out
}

/** Opaque red. ARGB. */
const val RED: Int = 0xFFFF0000.toInt()

/** Half photo, half tint, fully opaque. */
private fun blend(photo: Int, tint: Int): Int {
    fun channel(shift: Int) = (((photo ushr shift) and 0xFF) + ((tint ushr shift) and 0xFF)) / 2
    return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}
