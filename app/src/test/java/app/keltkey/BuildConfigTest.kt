package app.keltkey

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The `BuildConfig` fields of signed-build-policy T3 and fork-ready-builds T10, against the environment this test runs
 * in (fork-ready-builds design §9): the developer values as given after trimming (signed-build-policy M11), the list of
 * `‹APPLICATION_ID›.dev/` for a developer build and none for a key-less build (post-build-signing M4, T7), the key hash
 * of a key-less build (fork-ready-builds M8), the build id of signed-build-policy M19, and `LOGGING` of
 * release-without-logging T2. In the insecure build `POLICY_CERTIFICATES` is always empty (insecure-build M8, T5).
 */
class BuildConfigTest {

    /** The value the build injects for [name]: trimmed, "" when unset or blank (signed-build-policy §4.1). */
    private fun expected(name: String): String = System.getenv(name)?.trim().orEmpty()

    /** A developer build (post-build-signing M2): `APPLICATION_ID` is set. */
    private val developerBuild: Boolean = expected("APPLICATION_ID").isNotEmpty()

    @Test
    fun developerValuesAreTheTrimmedVariables() {
        assertEquals(expected("DEVELOPER_NAME"), BuildConfig.DEVELOPER_NAME)
        assertEquals(expected("DEVELOPER_EMAIL"), BuildConfig.DEVELOPER_EMAIL)
    }

    @Test
    fun policyCertificatesAreTheDevListOfADeveloperBuild() {
        // insecure-build M8, T5: the insecure build never has a list, whatever folders exist.
        if (BuildConfig.BUILD_TYPE == "insecure" || !developerBuild) {
            assertEquals("", BuildConfig.POLICY_CERTIFICATES)
            return
        }
        val file = File("signing-certificates/${expected("APPLICATION_ID")}.dev/certificates.txt")
        assertTrue("missing file ${file.path}", file.isFile)
        val listed = file.readLines().map(String::trim).filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { it.replace(":", "").lowercase() }
        assertEquals(listed.joinToString(","), BuildConfig.POLICY_CERTIFICATES)
    }

    @Test
    fun signingKeyIdIsTheKeyHashOfAKeyLessBuild() {
        if (developerBuild) {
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

    /** Unit tests run only on the dev build with logging and the insecure build (release-without-logging M24, T2; insecure-build M2). */
    @Test
    fun loggingIsOnInDevUnitTests() {
        assertTrue("BuildConfig.LOGGING", BuildConfig.LOGGING)
    }
}
