package app.keltkey.ui.onboarding

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The parse rules of the open-source license data (setup-settings-info-tabs T19, §7.1, §10): the sort
 * order of parts, the fallbacks for a missing name, version, license list or license entry, one text per
 * license, the titles of notices, that malformed input throws JSONException, the component labels of
 * T21 with a test mapping, and the original license files of MIT and BSD parts, which replace the generic texts.
 */
class LicensesTest {

    private fun about(libraries: String, licenses: String = LICENSES) = """{"libraries": [$libraries], "licenses": $licenses}"""
    private fun notices(vararg items: String) = """{"notices": [${items.joinToString(",")}]}"""
    private val noNotices = notices()
    private fun originals(vararg items: String) = """{"licenses": [${items.joinToString(",")}]}"""
    private val noOriginals = originals()
    private fun original(uniqueId: String, licenseId: String, content: String, path: String = "META-INF/LICENSE.txt") =
        """{"uniqueId": "$uniqueId", "licenseId": "$licenseId", "artifact": "$uniqueId:1", "path": "$path", "content": "$content"}"""

    @Test
    fun `parts are sorted case-insensitively by name, then by uniqueId`() {
        val info = parseLicenseInfo(
            about(
                """{"uniqueId": "g:b", "name": "beta", "licenses": ["Apache-2.0"]},
                   {"uniqueId": "g:a2", "name": "Alpha", "licenses": ["Apache-2.0"]},
                   {"uniqueId": "g:a1", "name": "alpha", "licenses": ["Apache-2.0"]}""",
            ),
            noNotices,
            noOriginals,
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
            noOriginals,
        )
        assertEquals(LicensedPart("g:one", "g:one", "1.0", emptyList()), info.parts[0])
        assertEquals(LicensedPart("g:two", "g:two", null, emptyList()), info.parts[1])
    }

    @Test
    fun `a license id missing from licenses is shown by its id and has no text`() {
        val info = parseLicenseInfo(about("""{"uniqueId": "g:x", "name": "X", "licenses": ["Unknown-1.0"]}"""), noNotices, noOriginals)
        assertEquals(listOf("Unknown-1.0"), info.parts.single().licenseNames)
        assertTrue(info.texts.isEmpty())
    }

    @Test
    fun `two parts naming one license give one text, and two licenses on one part give two`() {
        val info = parseLicenseInfo(
            about(
                """{"uniqueId": "g:a", "name": "A", "licenses": ["Apache-2.0"]},
                   {"uniqueId": "g:b", "name": "B", "licenses": ["Apache-2.0", "EPL-2.0"]}""",
            ),
            noNotices,
            noOriginals,
        )
        assertEquals(listOf("Apache License 2.0", "Eclipse Public License 2.0"), info.parts[1].licenseNames)
        assertEquals(
            listOf(LicenseText("Apache License 2.0", "Apache text"), LicenseText("Eclipse Public License 2.0", "EPL text")),
            info.texts,
        )
    }

    @Test
    fun `a license without a text is not in texts`() {
        val info = parseLicenseInfo(
            about("""{"uniqueId": "g:a", "name": "A", "licenses": ["MIT"]}""", """{"MIT": {"name": "MIT License"}}"""),
            noNotices,
            noOriginals,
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
            noOriginals,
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
            noOriginals,
        )
        assertEquals(listOf(Notice("Lib", null, "same")), info.notices)
        assertNull(info.notices.single().version)
    }

    @Test
    fun `a component license moves from its host to a part of its own without a version`() {
        val info = parseLicenseInfo(
            about("""{"uniqueId": "g:host", "name": "Host", "artifactVersion": "1.0", "licenses": ["Apache-2.0", "BSD-3-Clause"]}"""),
            noNotices,
            noOriginals,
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
                   {"uniqueId": "g:c", "name": "C", "licenses": ["Apache-2.0"]},
                   {"uniqueId": "g:m", "name": "M", "licenses": ["MPL-2.0"]}""",
                """{
                    "AFL-3.0": {"name": "Academic Free License v3.0", "content": "AFL text"},
                    "Apache-2.0": {"name": "Apache License 2.0", "content": "Apache text"},
                    "BSD-3-Clause": {"name": "BSD 3-Clause License", "content": "BSD text"},
                    "MPL-2.0": {"name": "Mozilla Public License 2.0", "content": "MPL text"}
                }""",
            ),
            noNotices,
            noOriginals,
            listOf(MAPPING),
        )
        assertEquals(
            listOf(
                LicenseText("Apache License 2.0", "Apache text"),
                LicenseText("Mozilla Public License 2.0", "MPL text"),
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
        val plain = parseLicenseInfo(json, noNotices, noOriginals, emptyList())
        val missingHost = parseLicenseInfo(json, noNotices, noOriginals, listOf(MAPPING.copy(hostUniqueId = "g:none")))
        val notNamed = parseLicenseInfo(json, noNotices, noOriginals, listOf(MAPPING))
        assertEquals(plain, missingHost)
        assertEquals(plain, notNamed)
        assertTrue(plain.texts.none { it.name == "BSD 3-Clause License" })
    }

    @Test
    fun `a part naming MIT shows its original license file, headed by the part, and never the generic text`() {
        val info = parseLicenseInfo(
            about("""{"uniqueId": "org.checkerframework:checker-qual", "name": "Checker Framework qualifiers", "artifactVersion": "3.42.0", "licenses": ["MIT"]}"""),
            noNotices,
            // JSON escapes: the content holds line feeds.
            originals(original("org.checkerframework:checker-qual", "MIT", "Checker Framework qualifiers\\nCopyright 2004-present\\n\\nMIT License: …")),
        )
        assertEquals(listOf("MIT License"), info.parts.single().licenseNames)
        assertEquals(
            listOf(LicenseText("MIT License", "Checker Framework qualifiers\nCopyright 2004-present\n\nMIT License: …", "Checker Framework qualifiers")),
            info.texts,
        )
        assertTrue(info.texts.none { it.content == "MIT text" })
    }

    @Test
    fun `a part naming MIT or a BSD license without an original file lists the license but shows no text`() {
        val info = parseLicenseInfo(
            about(
                """{"uniqueId": "g:m", "name": "M", "licenses": ["MIT"]},
                   {"uniqueId": "g:b", "name": "B", "licenses": ["BSD-2-Clause"]}""",
            ),
            noNotices,
            noOriginals,
        )
        assertEquals(listOf("BSD 2-Clause License"), info.parts.single { it.uniqueId == "g:b" }.licenseNames)
        assertEquals(listOf("MIT License"), info.parts.single { it.uniqueId == "g:m" }.licenseNames)
        assertTrue(info.texts.isEmpty())
    }

    @Test
    fun `original files join the other non-generic texts by license name, then component`() {
        val info = parseLicenseInfo(
            about(
                """{"uniqueId": "g:zeta", "name": "Zeta", "licenses": ["MIT"]},
                   {"uniqueId": "g:host", "name": "Host", "licenses": ["Apache-2.0", "BSD-3-Clause"]},
                   {"uniqueId": "g:alpha", "name": "Alpha", "licenses": ["BSD-2-Clause"]}""",
            ),
            noNotices,
            originals(original("g:zeta", "MIT", "zeta MIT"), original("g:alpha", "BSD-2-Clause", "alpha BSD")),
            listOf(MAPPING),
        )
        assertEquals(
            listOf(
                LicenseText("Apache License 2.0", "Apache text"),
                LicenseText("BSD 2-Clause License", "alpha BSD", "Alpha"),
                LicenseText("BSD 3-Clause License", "BSD text", "lib (in Host)"),
                LicenseText("MIT License", "zeta MIT", "Zeta"),
            ),
            info.texts,
        )
    }

    @Test
    fun `each part gets its own original, the same file twice is kept once and different files are all kept`() {
        val info = parseLicenseInfo(
            about(
                """{"uniqueId": "g:a", "name": "A", "licenses": ["MIT"]},
                   {"uniqueId": "g:b", "name": "B", "licenses": ["MIT"]},
                   {"uniqueId": "g:c", "name": "C", "licenses": ["MIT"]}""",
            ),
            noNotices,
            originals(
                original("g:a", "MIT", "same"),
                original("g:b", "MIT", "same", "LICENSE"),
                original("g:b", "MIT", "same", "META-INF/LICENSE"),
                original("g:c", "MIT", "second", "LICENSE"),
                original("g:c", "MIT", "first", "META-INF/LICENSE"),
            ),
        )
        assertEquals(
            listOf(
                LicenseText("MIT License", "same", "A"),
                LicenseText("MIT License", "same", "B"),
                LicenseText("MIT License", "second", "C"),
                LicenseText("MIT License", "first", "C"),
            ),
            info.texts,
        )
    }

    @Test
    fun `an original for a license the host moves to a component is ignored`() {
        val info = parseLicenseInfo(
            about("""{"uniqueId": "g:host", "name": "Host", "licenses": ["BSD-3-Clause"]}"""),
            noNotices,
            originals(original("g:host", "BSD-3-Clause", "host BSD")),
            listOf(MAPPING),
        )
        assertEquals(listOf(LicenseText("BSD 3-Clause License", "BSD text", "lib (in Host)")), info.texts)
    }

    @Test(expected = JSONException::class)
    fun `a missing libraries array throws`() {
        parseLicenseInfo("""{"licenses": {}}""", noNotices, noOriginals)
    }

    @Test(expected = JSONException::class)
    fun `a missing licenses object throws`() {
        parseLicenseInfo("""{"libraries": []}""", noNotices, noOriginals)
    }

    @Test(expected = JSONException::class)
    fun `a missing notices array throws`() {
        parseLicenseInfo(about(""), "{}", noOriginals)
    }

    @Test(expected = JSONException::class)
    fun `a missing array of original license files throws`() {
        parseLicenseInfo(about(""), noNotices, "{}")
    }

    @Test(expected = JSONException::class)
    fun `an original license file without content throws`() {
        parseLicenseInfo(about(""), noNotices, originals("""{"uniqueId": "g:a", "licenseId": "MIT"}"""))
    }

    @Test(expected = JSONException::class)
    fun `a library without uniqueId throws`() {
        parseLicenseInfo(about("""{"name": "Nameless"}"""), noNotices, noOriginals)
    }

    @Test(expected = JSONException::class)
    fun `a notice without uniqueId throws`() {
        parseLicenseInfo(about(""), notices("""{"content": "n"}"""), noOriginals)
    }

    private companion object {
        val MAPPING = ComponentLicense("g:host", "BSD-3-Clause", "lib", "lib (in Host)")
        const val LICENSES = """{
            "Apache-2.0": {"name": "Apache License 2.0", "content": "Apache text"},
            "BSD-2-Clause": {"name": "BSD 2-Clause License", "content": "BSD-2 text"},
            "BSD-3-Clause": {"name": "BSD 3-Clause License", "content": "BSD text"},
            "EPL-2.0": {"name": "Eclipse Public License 2.0", "content": "EPL text"},
            "MIT": {"name": "MIT License", "content": "MIT text"}
        }"""
    }
}
