package app.efitmi.android.photo

import app.efitmi.core.Mask
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class OverlayTest {
    private val grey = 0xFF808080.toInt()

    @Test
    fun `only person pixels change, and they become half red`() {
        // 2 x 2 photo; mask marks only the top-right pixel.
        val photo = IntArray(4) { grey }
        val mask = Mask(2, 2, booleanArrayOf(false, true, false, false))
        val out = tintPersonPixels(photo, 2, 2, mask)
        assertEquals(grey, out[0])
        assertEquals(grey, out[2])
        assertEquals(grey, out[3])
        // Average of grey (128,128,128) and red (255,0,0), rounded down: (191, 64, 64) = BF 40 40.
        assertEquals(0xFFBF4040.toInt(), out[1])
    }

    @Test
    fun `the input photo is not modified`() {
        val photo = IntArray(4) { grey }
        tintPersonPixels(photo, 2, 2, Mask(2, 2, BooleanArray(4) { true }))
        assertContentEquals(IntArray(4) { grey }, photo)
    }

    @Test
    fun `a mask of a different size is stretched over the photo`() {
        // 4 x 2 photo, 2 x 1 mask whose right half is person: the right two columns tint.
        val photo = IntArray(8) { grey }
        val mask = Mask(2, 1, booleanArrayOf(false, true))
        val out = tintPersonPixels(photo, 4, 2, mask)
        for (y in 0 until 2) for (x in 0 until 4) {
            assertEquals(x >= 2, out[y * 4 + x] != grey, "pixel ($x, $y)")
        }
    }

    @Test
    fun `a photo whose pixel count does not match its size is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            tintPersonPixels(IntArray(5), 2, 2, Mask(2, 2, BooleanArray(4)))
        }
    }
}
