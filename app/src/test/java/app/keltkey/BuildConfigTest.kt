package app.keltkey

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The `BuildConfig` fields of signed-build-policy T3, against the environment this test runs in (design §9): the
 * developer values as given after trimming (M11), the debug list normalised (M8), and the build id of M19.
 */
class BuildConfigTest {

    /** The value the build injects for [name]: trimmed, "" when unset or blank (signed-build-policy §4.1). */
    private fun expected(name: String): String = System.getenv(name)?.trim().orEmpty()

    @Test
    fun developerValuesAreTheTrimmedVariables() {
        assertEquals(expected("DEVELOPER_NAME"), BuildConfig.DEVELOPER_NAME)
        assertEquals(expected("DEVELOPER_EMAIL"), BuildConfig.DEVELOPER_EMAIL)
    }

    @Test
    fun policyCertificatesAreTheDebugList() {
        val file = File("signing-certificates/debug.txt")
        assertTrue("missing file ${file.path}", file.isFile)
        val listed = file.readLines().map(String::trim).filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { it.replace(":", "").lowercase() }
        assertEquals(listed.joinToString(","), BuildConfig.POLICY_CERTIFICATES)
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
}
