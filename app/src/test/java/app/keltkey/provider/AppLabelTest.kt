package app.keltkey.provider

import org.junit.Assert.assertEquals
import org.junit.Test

/** The app label shown in the app-check question (network-on-request T8, §5.5). */
class AppLabelTest {

    @Test
    fun controlAndSeparatorCharactersBecomeSpaces() {
        assertEquals("DB Navigator", sanitizeAppLabel("DB\nNavigator", "pkg"))
        assertEquals("DB Navigator", sanitizeAppLabel("DB\u2028Navigator", "pkg"))
        assertEquals("DB Navigator", sanitizeAppLabel("DB\u202ENavigator", "pkg"))
        assertEquals("DB Navigator", sanitizeAppLabel("DB\u2029Navigator", "pkg"))
    }

    @Test
    fun whitespaceRunsCollapseAndTrim() {
        assertEquals("DB Navigator", sanitizeAppLabel("  DB \t  Navigator  ", "pkg"))
    }

    @Test
    fun cutAfterSixtyCodePoints() {
        val long = "a".repeat(59) + "\uD83D\uDE00" + "bcd"
        assertEquals("a".repeat(59) + "\uD83D\uDE00" + "…", sanitizeAppLabel(long, "pkg"))
        val exact = "a".repeat(60)
        assertEquals(exact, sanitizeAppLabel(exact, "pkg"))
    }

    @Test
    fun emptyOrNullGivesTheFallback() {
        assertEquals("com.example.app", sanitizeAppLabel(" \n\u200B ", "com.example.app"))
        assertEquals("com.example.app", sanitizeAppLabel(null, "com.example.app"))
    }
}
