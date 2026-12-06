package app.efitmi.android.camera

import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TiltTest {
    private val g = 9.81f
    private fun rad(deg: Double) = Math.toRadians(deg)

    @Test
    fun `upright in portrait is level`() {
        val t = assertNotNull(tiltFromGravity(0f, g, 0f))
        assertEquals(0.0, t.pitchDeg, 1e-9)
        assertEquals(0.0, t.rollDeg, 1e-9)
        assertTrue(t.isWithin(MAX_TILT_DEGREES))
    }

    @Test
    fun `leaning the top of the phone back points the camera down`() {
        // Top tilted away from the person by 10 degrees: some of "up" now points out of the screen (+z).
        val a = rad(10.0)
        val t = assertNotNull(tiltFromGravity(0f, (g * cos(a)).toFloat(), (g * sin(a)).toFloat()))
        assertEquals(-10.0, t.pitchDeg, 1e-4) // negative = camera looking down
        assertEquals(0.0, t.rollDeg, 1e-4)
        assertFalse(t.isWithin(MAX_TILT_DEGREES))
    }

    @Test
    fun `leaning the top of the phone forward points the camera up`() {
        val a = rad(10.0)
        val t = assertNotNull(tiltFromGravity(0f, (g * cos(a)).toFloat(), (-g * sin(a)).toFloat()))
        assertEquals(10.0, t.pitchDeg, 1e-4)
    }

    @Test
    fun `turning the phone about the camera axis shows up as roll, not pitch`() {
        val a = rad(5.0)
        val t = assertNotNull(tiltFromGravity((g * sin(a)).toFloat(), (g * cos(a)).toFloat(), 0f))
        assertEquals(5.0, t.rollDeg, 1e-4)
        assertEquals(0.0, t.pitchDeg, 1e-4)
    }

    @Test
    fun `the limit is inclusive and applies to pitch and roll separately`() {
        assertTrue(Tilt(3.0, -3.0).isWithin(3.0))
        assertFalse(Tilt(3.1, 0.0).isWithin(3.0))
        assertFalse(Tilt(0.0, -3.1).isWithin(3.0))
    }

    @Test
    fun `a phone lying flat or upside down is nowhere near level`() {
        assertFalse(assertNotNull(tiltFromGravity(0f, 0f, g)).isWithin(MAX_TILT_DEGREES))   // flat, screen up
        assertFalse(assertNotNull(tiltFromGravity(0f, -g, 0f)).isWithin(MAX_TILT_DEGREES))  // upside down
    }

    @Test
    fun `an unusable reading gives no tilt, never a guessed one`() {
        assertNull(tiltFromGravity(0f, 0f, 0f))
        assertNull(tiltFromGravity(Float.NaN, g, 0f))
        assertNull(tiltFromGravity(0f, Float.POSITIVE_INFINITY, 0f))
    }
}
