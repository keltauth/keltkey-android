package net.keltsch.keltkey.ui.onboarding

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The parse rules of the open-source license data (setup-settings-info-tabs T19, §7.1, §10): the sort
 * order of parts, the fallbacks for a missing name, version, license list or license entry, one text per
 * license, the titles of notices, that malformed input throws JSONException, and the component labels of
 * T21 with a test mapping.
 */
class LicensesTest {

    private fun about(libraries: String, licenses: String = LICENSES) = """{"libraries": [$libraries], "licenses": $licenses}"""
    private fun notices(vararg items: String) = """{"notices": [${items.joinToString(",")}]}"""
    private val noNotices = notices()

    @Test
    fun `parts are sorted case-insensitively by name, then by uniqueId`() {
        val info = parseLicenseInfo(
            about(
                """{"uniqueId": "g:b", "name": "beta", "licenses": ["Apache-2.0"]},
                   {"uniqueId": "g:a2", "name": "Alpha", "licenses": ["Apache-2.0"]},
                   {"uniqueId": "g:a1", "name": "alpha", "licenses": ["Apache-2.0"]}""",
            ),
            noNotices,
        )
        assertEquals(listOf("g:a1", "g:a2", "g:b"), info.parts.map { it.uniqueId })
    }

    @Test
    fun `a missing or blank name is the uniqueId and a missing or blank version is none`() {
        val info = parseLicenseInfo(
            about(
                """{"uniqueId": "g:one", "artifactVersion": "1.0"},
                   {"uniqueId": "g:two", "name": " ", "artifactVersion": ""}""",
            ),
            noNotices,
        )
        assertEquals(LicensedPart("g:one", "g:one", "1.0", emptyList()), info.parts[0])
        assertEquals(LicensedPart("g:two", "g:two", null, emptyList()), info.parts[1])
    }

    @Test
    fun `a license id missing from licenses is shown by its id and has no text`() {
        val info = parseLicenseInfo(about("""{"uniqueId": "g:x", "name": "X", "licenses": ["Unknown-1.0"]}"""), noNotices)
        assertEquals(listOf("Unknown-1.0"), info.parts.single().licenseNames)
        assertTrue(info.texts.isEmpty())
    }

    @Test
    fun `two parts naming one license give one text, and two licenses on one part give two`() {
        val info = parseLicenseInfo(
            about(
                """{"uniqueId": "g:a", "name": "A", "licenses": ["Apache-2.0"]},
                   {"uniqueId": "g:b", "name": "B", "licenses": ["Apache-2.0", "BSD-3-Clause"]}""",
            ),
            noNotices,
        )
        assertEquals(listOf("Apache License 2.0", "BSD 3-Clause License"), info.parts[1].licenseNames)
        assertEquals(
            listOf(LicenseText("Apache License 2.0", "Apache text"), LicenseText("BSD 3-Clause License", "BSD text")),
            info.texts,
        )
    }

    @Test
    fun `a license without a text is not in texts`() {
        val info = parseLicenseInfo(
            about("""{"uniqueId": "g:a", "name": "A", "licenses": ["MIT"]}""", """{"MIT": {"name": "MIT License"}}"""),
            noNotices,
        )
        assertEquals(listOf("MIT License"), info.parts.single().licenseNames)
        assertTrue(info.texts.isEmpty())
    }

    @Test
    fun `a notice is titled by its part, by its part without -android, or by its uniqueId`() {
        val info = parseLicenseInfo(
            about(
                """{"uniqueId": "g:lib", "name": "Lib", "licenses": ["Apache-2.0"]},
                   {"uniqueId": "g:kmp", "name": "Kmp", "licenses": ["Apache-2.0"]}""",
            ),
            notices(
                """{"uniqueId": "g:lib", "version": "1", "path": "META-INF/NOTICE", "content": "n1"}""",
                """{"uniqueId": "g:kmp-android", "version": "2", "path": "META-INF/NOTICE", "content": "n2"}""",
                """{"uniqueId": "g:other", "path": "NOTICE.txt", "content": "n3"}""",
            ),
        )
        assertEquals(
            listOf(Notice("g:other", null, "n3"), Notice("Kmp", "2", "n2"), Notice("Lib", "1", "n1")),
            info.notices,
        )
    }

    @Test
    fun `a blank notice is skipped and the same text twice for one part is kept once`() {
        val info = parseLicenseInfo(
            about("""{"uniqueId": "g:lib", "name": "Lib"}"""),
            notices(
                """{"uniqueId": "g:lib", "path": "a/NOTICE", "content": "same"}""",
                """{"uniqueId": "g:lib", "path": "b/NOTICE", "content": "same"}""",
                """{"uniqueId": "g:lib", "path": "c/NOTICE", "content": "  "}""",
            ),
        )
        assertEquals(listOf(Notice("Lib", null, "same")), info.notices)
        assertNull(info.notices.single().version)
    }

    @Test
    fun `a component license moves from its host to a part of its own without a version`() {
        val info = parseLicenseInfo(
            about("""{"uniqueId": "g:host", "name": "Host", "artifactVersion": "1.0", "licenses": ["Apache-2.0", "BSD-3-Clause"]}"""),
            noNotices,
            listOf(MAPPING),
        )
        assertEquals(
            listOf(
                LicensedPart("g:host", "Host", "1.0", listOf("Apache License 2.0")),
                LicensedPart("lib", "lib (in Host)", null, listOf("BSD 3-Clause License")),
            ),
            info.parts,
        )
        assertEquals(
            listOf(LicenseText("Apache License 2.0", "Apache text"), LicenseText("BSD 3-Clause License", "BSD text", "lib (in Host)")),
            info.texts,
        )
    }

    @Test
    fun `generic license texts come first, then the others by name`() {
        val info = parseLicenseInfo(
            about(
                """{"uniqueId": "g:a", "name": "A", "licenses": ["AFL-3.0"]},
                   {"uniqueId": "g:host", "name": "Host", "licenses": ["BSD-3-Clause"]},
                   {"uniqueId": "g:c", "name": "C", "licenses": ["Apache-2.0"]}""",
                """{
                    "AFL-3.0": {"name": "Academic Free License v3.0", "content": "AFL text"},
                    "Apache-2.0": {"name": "Apache License 2.0", "content": "Apache text"},
                    "BSD-3-Clause": {"name": "BSD 3-Clause License", "content": "BSD text"}
                }""",
            ),
            noNotices,
            listOf(MAPPING),
        )
        assertEquals(
            listOf(
                LicenseText("Apache License 2.0", "Apache text"),
                LicenseText("Academic Free License v3.0", "AFL text"),
                LicenseText("BSD 3-Clause License", "BSD text", "lib (in Host)"),
            ),
            info.texts,
        )
    }

    @Test
    fun `a mapping whose host is missing or does not name the license changes nothing`() {
        val json = about(
            """{"uniqueId": "g:host", "name": "Host", "licenses": ["Apache-2.0"]},
               {"uniqueId": "g:b", "name": "B", "licenses": ["BSD-3-Clause"]}""",
        )
        val plain = parseLicenseInfo(json, noNotices, emptyList())
        val missingHost = parseLicenseInfo(json, noNotices, listOf(MAPPING.copy(hostUniqueId = "g:none")))
        val notNamed = parseLicenseInfo(json, noNotices, listOf(MAPPING))
        assertEquals(plain, missingHost)
        assertEquals(plain, notNamed)
        assertNull(plain.texts.single { it.name == "BSD 3-Clause License" }.component)
    }

    @Test(expected = JSONException::class)
    fun `a missing libraries array throws`() {
        parseLicenseInfo("""{"licenses": {}}""", noNotices)
    }

    @Test(expected = JSONException::class)
    fun `a missing licenses object throws`() {
        parseLicenseInfo("""{"libraries": []}""", noNotices)
    }

    @Test(expected = JSONException::class)
    fun `a missing notices array throws`() {
        parseLicenseInfo(about(""), "{}")
    }

    @Test(expected = JSONException::class)
    fun `a library without uniqueId throws`() {
        parseLicenseInfo(about("""{"name": "Nameless"}"""), noNotices)
    }

    @Test(expected = JSONException::class)
    fun `a notice without uniqueId throws`() {
        parseLicenseInfo(about(""), notices("""{"content": "n"}"""))
    }

    private companion object {
        val MAPPING = ComponentLicense("g:host", "BSD-3-Clause", "lib", "lib (in Host)")
        const val LICENSES = """{
            "Apache-2.0": {"name": "Apache License 2.0", "content": "Apache text"},
            "BSD-3-Clause": {"name": "BSD 3-Clause License", "content": "BSD text"}
        }"""
    }
}
