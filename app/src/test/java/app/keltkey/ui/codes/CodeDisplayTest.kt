package app.keltkey.ui.codes

import org.junit.Assert.assertEquals
import org.junit.Test

/** The digits the shared code element and the safety net read (talkback-focus-after-prompt T8, §6.9). */
class CodeDisplayTest {

    @Test
    fun spokenDigitsSeparatesEveryDigitBySpaces() {
        assertEquals("1 2 3 4 5 6", spokenDigits("123456"))
    }
}
