package app.keltkey.buildlogic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The app id rules of buildSrc's AppIds.kt (fork-ready-builds T4; post-build-signing M12, M13, T1): the pattern, only
 * `localhost.` reserved, and the key-less app ids and names, with and without a pull request number.
 */
class AppIdsTest {

    @Test
    fun validIdsPass() {
        listOf("app.keltkey", "org.example.keltkey", "com.my_site.keltkey", "A1.b_2", "app.keltkey.dev").forEach {
            assertNull(it, appIdProblem(it))
            assertNull(it, folderNameProblem(it))
        }
    }

    @Test
    fun malformedIdsFail() {
        listOf("keltkey", "app.1keltkey", "app.kelt-key", "app..keltkey", "_app.keltkey", "app.keltkey.").forEach {
            assertEquals(it, "APPLICATION_ID $it is not an app id: $APP_ID_RULE", appIdProblem(it))
            assertEquals(it, APP_ID_RULE, folderNameProblem(it))
        }
    }

    @Test
    fun onlyLocalhostIsReserved() {
        assertEquals("APPLICATION_ID $RESERVED_RULE", appIdProblem("localhost.x"))
        assertEquals("it $RESERVED_RULE", folderNameProblem("localhost.keltkey.k1a2b3c4"))
        assertNull(appIdProblem("invalid.x"))
        assertNull(folderNameProblem("invalid.keltkey"))
        assertNull(appIdProblem("localhostx.keltkey"))
    }

    @Test
    fun releasePlaceholderIsReserved() {
        assertEquals("localhost.keltkey.unset", RELEASE_PLACEHOLDER)
        assertEquals("APPLICATION_ID $RESERVED_RULE", appIdProblem(RELEASE_PLACEHOLDER))
    }

    @Test
    fun keyLessIds() {
        assertEquals("localhost.keltkey.pr12.k1a2b3c4", keyLessApplicationId("1a2b3c4", "12"))
        assertEquals("localhost.keltkey.k1a2b3c4", keyLessApplicationId("1a2b3c4", null))
        assertEquals("KeltKey PR #12", keyLessAppName("KeltKey", "1a2b3c4", "12"))
        assertEquals("KeltKey 1a2b3c4", keyLessAppName("KeltKey", "1a2b3c4", null))
    }
}
