package app.efitmi.android

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HeightInputTest {
    @Test
    fun `plain numbers are read, with whitespace and either decimal mark`() {
        assertEquals(175.0, parseHeightCm("175"))
        assertEquals(175.5, parseHeightCm(" 175.5 "))
        assertEquals(175.5, parseHeightCm("175,5"))
    }

    @Test
    fun `there is no default so anything unusable is null`() {
        for (text in listOf("", "   ", "abc", "17x", "1,2,3", "-170", "0", "NaN", "Infinity", "-Infinity")) {
            assertNull(parseHeightCm(text), "\"$text\" must not become a height")
        }
    }

    @Test
    fun `a height in metres is read as typed, so the model's range check refuses it`() {
        // 1.75 is a valid number but not a height in centimetres. Rejecting it
        // is Measurer's job (HEIGHT_OUT_OF_RANGE, with advice), not a silent "fix".
        assertEquals(1.75, parseHeightCm("1.75"))
    }
}
