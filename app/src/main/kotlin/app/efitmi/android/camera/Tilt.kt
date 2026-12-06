package app.efitmi.android.camera

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * How far the phone is from being held upright (portrait) with its back camera
 * looking straight ahead, in degrees.
 *
 * - [pitchDeg]: where the camera points. Positive = up, negative = down.
 * - [rollDeg]: how far the phone is turned about the direction the camera looks
 *   (a tilted horizon). Zero when upright.
 */
class Tilt(val pitchDeg: Double, val rollDeg: Double) {
    fun isWithin(maxDeg: Double): Boolean = abs(pitchDeg) <= maxDeg && abs(rollDeg) <= maxDeg
}

/**
 * The most the phone may be tilted when a photo is taken.
 *
 * This is a design choice, not a measured one. Tilting the camera makes things
 * at the top and bottom of the picture look larger or smaller than things in the
 * middle, and the chest, waist and hip sit in the middle. By simple geometry
 * a 3 degree tilt changes the apparent size of a body part about 10 degrees off
 * the middle of the frame by roughly 1%, about 1 cm on a 100 cm girth. That is
 * small against the 4-5 cm typical error, and a tighter limit would make the
 * shutter hard to satisfy by hand. Not checked against real photos.
 */
const val MAX_TILT_DEGREES = 3.0

/**
 * Turns a gravity reading into a [Tilt], or null if the reading is unusable.
 *
 * (x, y, z) are in the phone's own axes, in m/s2, with Android's sign convention:
 * the reading points UP, away from the ground. x runs across the screen to the
 * right, y up the screen, z out of the screen toward the person holding it. So
 * upright in portrait reads (0, +g, 0), and the back camera looks along -z.
 */
fun tiltFromGravity(x: Float, y: Float, z: Float): Tilt? {
    val g = sqrt((x * x + y * y + z * z).toDouble())
    // A reading near zero means free fall or a broken sensor; NaN means garbage.
    if (!g.isFinite() || g < 1.0) return null
    // The camera looks along -z, so its height above the horizon is the part of -z that points up.
    val pitch = Math.toDegrees(asin((-z / g).coerceIn(-1.0, 1.0)))
    // Upright: all of "up" lies along +y. Any x component is the phone turned about the camera axis.
    val roll = Math.toDegrees(atan2(x.toDouble(), y.toDouble()))
    return Tilt(pitch, roll)
}
