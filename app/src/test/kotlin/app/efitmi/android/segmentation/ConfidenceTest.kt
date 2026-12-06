package app.efitmi.android.segmentation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConfidenceTest {
    @Test
    fun `pixels at or above the threshold are person, below are not`() {
        val c = Confidence(4, 1, floatArrayOf(0.0f, 0.49f, PERSON_THRESHOLD, 1.0f))
        val m = c.toMask()
        assertEquals(listOf(false, false, true, true), (0 until 4).map { m[it, 0] })
    }

    @Test
    fun `a custom threshold is honoured`() {
        val c = Confidence(3, 1, floatArrayOf(0.2f, 0.6f, 0.9f))
        val m = c.toMask(threshold = 0.8f)
        assertEquals(listOf(false, false, true), (0 until 3).map { m[it, 0] })
    }

    @Test
    fun `a corrupt NaN pixel is never person`() {
        val m = Confidence(2, 1, floatArrayOf(Float.NaN, 1.0f)).toMask()
        assertFalse(m[0, 0])
        assertTrue(m[1, 0])
    }

    @Test
    fun `layout is row-major with the origin at the top left`() {
        // 4 wide, 3 tall; the only person pixel is x=2, y=1.
        val values = FloatArray(12).also { it[1 * 4 + 2] = 1.0f }
        val m = Confidence(4, 3, values).toMask()
        assertEquals(4, m.width)
        assertEquals(3, m.height)
        for (y in 0 until 3) for (x in 0 until 4) {
            assertEquals(x == 2 && y == 1, m[x, y], "pixel ($x, $y)")
        }
    }

    @Test
    fun `a map whose size does not match its dimensions is rejected`() {
        assertFailsWith<IllegalArgumentException> { Confidence(3, 3, FloatArray(8)) }
    }
}
