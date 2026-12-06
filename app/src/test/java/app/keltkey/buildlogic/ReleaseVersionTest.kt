package app.keltkey.buildlogic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The release version rules of buildSrc's ReleaseVersion.kt (play-release-build M5, T6): a versionCode from 1 to
 * Google Play's highest without leading zeros, and a version name of 1 to 50 ASCII letters, digits, ., _ and -.
 */
class ReleaseVersionTest {

    @Test
    fun validCodesPass() {
        listOf("1", "10000", "2100000000").forEach { assertNull(it, releaseVersionCodeProblem(it)) }
    }

    @Test
    fun invalidCodesFail() {
        listOf("0", "01", "2100000001", "99999999999", "-1", "1.0", "1e3", "\u0661").forEach {
            assertEquals(
                it,
                "RELEASE_VERSION_CODE $it is not a versionCode: a whole number from 1 to 2100000000, without leading zeros.",
                releaseVersionCodeProblem(it),
            )
        }
    }

    @Test
    fun validNamesPass() {
        listOf("1.2.3", "diagnostic-3", "a", "a".repeat(50)).forEach { assertNull(it, releaseVersionNameProblem(it)) }
    }

    @Test
    fun invalidNamesFail() {
        listOf("a".repeat(51), ".1", "-x", "1 2", "1/2", "ä").forEach {
            assertEquals(
                it,
                "RELEASE_VERSION_NAME $it is not a version name: 1 to 50 letters, digits, ., _ and -, starting with a " +
                    "letter or digit.",
                releaseVersionNameProblem(it),
            )
        }
    }

    @Test
    fun maxVersionCode() {
        assertEquals(2100000000, MAX_VERSION_CODE)
    }
}
