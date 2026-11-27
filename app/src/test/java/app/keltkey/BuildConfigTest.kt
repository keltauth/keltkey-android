package app.keltkey

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The `BuildConfig` fields of signed-build-policy T3 and fork-ready-builds T10, against the environment this test runs
 * in (fork-ready-builds design §9): the developer values as given after trimming (signed-build-policy M11), the debug
 * list of `APPLICATION_ID`'s folder for an own key and none for a key-less build, the key hash of a key-less build
 * (fork-ready-builds M8), the build id of signed-build-policy M19, and `LOGGING` of release-without-logging T2.
 */
class BuildConfigTest {

    /** The value the build injects for [name]: trimmed, "" when unset or blank (signed-build-policy §4.1). */
    private fun expected(name: String): String = System.getenv(name)?.trim().orEmpty()

    /** An own key (fork-ready-builds requirements glossary): all four variables set, alias not `androiddebugkey`. */
    private val ownKey: Boolean =
        listOf("KELTKEY_DEV_KEYSTORE_FILE", "KELTKEY_DEV_KEYSTORE_PASSWORD", "KELTKEY_DEV_KEY_ALIAS", "KELTKEY_DEV_KEY_PASSWORD")
            .all { !System.getenv(it).isNullOrBlank() } &&
            !System.getenv("KELTKEY_DEV_KEY_ALIAS").equals("androiddebugkey", ignoreCase = true)

    @Test
    fun developerValuesAreTheTrimmedVariables() {
        assertEquals(expected("DEVELOPER_NAME"), BuildConfig.DEVELOPER_NAME)
        assertEquals(expected("DEVELOPER_EMAIL"), BuildConfig.DEVELOPER_EMAIL)
    }

    @Test
    fun policyCertificatesAreTheDebugListOfAnOwnKey() {
        if (!ownKey) {
            assertEquals("", BuildConfig.POLICY_CERTIFICATES)
            return
        }
        val file = File("signing-certificates/${expected("APPLICATION_ID")}/debug.txt")
        assertTrue("missing file ${file.path}", file.isFile)
        val listed = file.readLines().map(String::trim).filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { it.replace(":", "").lowercase() }
        assertEquals(listed.joinToString(","), BuildConfig.POLICY_CERTIFICATES)
    }

    @Test
    fun signingKeyIdIsTheKeyHashOfAKeyLessBuild() {
        if (ownKey) {
            assertEquals("", BuildConfig.SIGNING_KEY_ID)
        } else {
            assertTrue("SIGNING_KEY_ID \"${BuildConfig.SIGNING_KEY_ID}\"", Regex("^[0-9a-f]{7}$").matches(BuildConfig.SIGNING_KEY_ID))
        }
    }

    @Test
    fun buildIdNamesTheRun() {
        val id = BuildConfig.BUILD_ID
        when {
            System.getenv("GITHUB_ACTIONS") != "true" -> assertEquals("", id)
            expected("PR_NUMBER").isNotEmpty() ->
                assertTrue("BUILD_ID \"$id\"", Regex("""^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+#[1-9][0-9]* \([0-9a-f]{7}\)$""").matches(id))
            else -> assertTrue("BUILD_ID \"$id\"", Regex("""^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+@[0-9a-f]{7}$""").matches(id))
        }
    }

    /** Unit tests run only on the dev build with logging (release-without-logging M24, T2). */
    @Test
    fun loggingIsOnInDevUnitTests() {
        assertTrue("BuildConfig.LOGGING", BuildConfig.LOGGING)
    }
}
