package app.efitmi.android

/**
 * Reads the height the person typed, in centimetres.
 *
 * Returns null for anything that is not a usable number, and the caller must
 * treat null as "no height yet": there is deliberately no default. (A default
 * height is how the first version of this project produced plausible but
 * unfounded numbers.) Whether the height is one the model was validated on is
 * decided by `Measurer`, which refuses with advice, not here.
 *
 * A comma is accepted as the decimal mark because many phone keyboards use it.
 */
fun parseHeightCm(text: String): Double? {
    val value = text.trim().replace(',', '.').toDoubleOrNull() ?: return null
    // toDoubleOrNull accepts "NaN" and "Infinity"; neither is a height.
    return if (value.isFinite() && value > 0.0) value else null
}
