package app.keltkey.net

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the left-out Public Suffix List (FIND-01): OkHttp's copy is not packaged (checkDevAssets,
 * checkReleaseAssets), so no app code may use an OkHttp feature that reads it, cookies or
 * HttpUrl.topPrivateDomain. The unit tests run in the app module's directory.
 */
class OkHttpUsageTest {

    @Test
    fun `no app code uses an OkHttp feature that reads the Public Suffix List`() {
        val sources = File("src/main/java").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("no Kotlin sources found under src/main/java", sources.isNotEmpty())
        val hits = sources.flatMap { file ->
            file.readLines().mapIndexedNotNull { i, line ->
                FORBIDDEN.firstOrNull { it in line }?.let { "${file.path}:${i + 1}: $it" }
            }
        }
        assertTrue("OkHttp features that read the Public Suffix List:\n" + hits.joinToString("\n"), hits.isEmpty())
    }

    private companion object {
        val FORBIDDEN = listOf(
            "import okhttp3.Cookie",
            "import okhttp3.CookieJar",
            "import okhttp3.internal.publicsuffix",
            ".cookieJar(",
            "topPrivateDomain",
        )
    }
}
