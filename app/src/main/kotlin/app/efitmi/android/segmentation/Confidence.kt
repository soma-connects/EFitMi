package app.efitmi.android.segmentation

import app.efitmi.core.Mask

/**
 * What a person-segmentation model returns: for every pixel, how sure it is
 * (0 = background, 1 = person) that the pixel belongs to the person.
 *
 * Row-major with (0, 0) at the top left, the same layout as [Mask].
 */
class Confidence(val width: Int, val height: Int, val values: FloatArray) {
    init {
        require(width > 0 && height > 0) { "confidence map must be at least 1x1, got ${width}x$height" }
        require(values.size == width * height) { "confidence map is ${width}x$height but holds ${values.size} values" }
    }
}

/**
 * Pixels at least this confident count as person.
 *
 * 0.5 is the natural cut between "more likely person than not" and the
 * opposite, and it is the only value we can defend today. It is NOT tuned:
 * BodyM contains masks but no photos, so there is nothing to tune it against,
 * and tuning it on one person's tape measure would be fitting to a test set.
 * Raising it makes every silhouette narrower, lowering it wider, and a change
 * of one pixel per edge moves a girth by a centimetre or more at this
 * resolution, so treat any change here as a change to the measurement.
 */
const val PERSON_THRESHOLD = 0.5f

/**
 * The yes/no silhouette [app.efitmi.core] measures. A value of NaN is never
 * person: a corrupt pixel must not widen the body.
 */
fun Confidence.toMask(threshold: Float = PERSON_THRESHOLD): Mask =
    Mask(width, height, BooleanArray(values.size) { values[it] >= threshold })
