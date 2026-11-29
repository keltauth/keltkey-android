package app.keltkey.ui.onboarding

import app.keltkey.buildlogic.EXEMPT_FROM_ORIGINAL_FILE
import app.keltkey.buildlogic.isLicenseText
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the release variant's generated license data (setup-settings-info-tabs T20, §9.3, §10): every
 * shipped `implementation` dependency is listed, every named license has its text, the Apache License 2.0
 * text, KeltKey's MIT text, the Material Symbols entry and the Public Suffix List entry with the Mozilla Public
 * License 2.0 text are there, every part naming MIT or a BSD license has
 * its original license file (except libyuv's BSD-3-Clause in camera-core, T21, shown as the libyuv line), every
 * license text other than the generic ones belongs to exactly one component named in its heading, the generic
 * MIT and BSD texts are never shown, no AboutLibraries artifact is listed, and every notice belongs to a listed
 * part. The paths come from the system properties set in app/build.gradle.kts; the unit tests run in the app
 * module's directory.
 */
class LicenseDataTest {

    private val aboutLibrariesFile by lazy { generatedFile("keltkey.aboutLibrariesJson") }
    private val licenseTextsDir by lazy { generatedFile("keltkey.licenseTextsDir") }
    private val about by lazy { JSONObject(aboutLibrariesFile.readText()) }
    private val licenses by lazy { about.getJSONObject("licenses") }
    private val libraries by lazy {
        val array = about.getJSONArray("libraries")
        (0 until array.length()).map { array.getJSONObject(it) }
    }
    private val uniqueIds by lazy { libraries.map { it.getString("uniqueId") }.toSet() }
    private val originalsJson by lazy { File(licenseTextsDir, "third_party_licenses.json").readText() }
    private val originals by lazy {
        val array = JSONObject(originalsJson).getJSONArray("licenses")
        (0 until array.length()).map { array.getJSONObject(it) }
    }
    private val info by lazy {
        parseLicenseInfo(aboutLibrariesFile.readText(), File(licenseTextsDir, "third_party_notices.json").readText(), originalsJson)
    }

    private fun generatedFile(property: String): File {
        val path = System.getProperty(property) ?: throw AssertionError("System property $property is not set; run the tests through Gradle")
        return File(path).also { assertTrue("$property: $path does not exist", it.exists()) }
    }

    private fun licenseIds(library: JSONObject): List<String> {
        val ids = library.optJSONArray("licenses") ?: return emptyList()
        return (0 until ids.length()).map { ids.getString(it) }
    }

    @Test
    fun `every implementation dependency is listed`() {
        val aliases = Regex("""^\s*implementation\(libs\.([A-Za-z0-9.]+)\)""", RegexOption.MULTILINE)
            .findAll(File("build.gradle.kts").readText())
            .map { it.groupValues[1].replace('.', '-') }
            .toList()
        assertTrue("only ${aliases.size} implementation(libs.…) lines found", aliases.size >= 15)
        val catalog = libraryCoordinates(File("../gradle/libs.versions.toml").readText())
        for (alias in aliases) {
            val coordinate = catalog[alias] ?: throw AssertionError("libs.versions.toml has no library alias $alias")
            assertTrue("$coordinate ($alias) is missing from aboutlibraries.json", coordinate in uniqueIds)
        }
    }

    @Test
    fun `the Apache License 2_0 text is there`() {
        val content = licenses.getJSONObject("Apache-2.0").getString("content")
        for (part in listOf("Apache License", "Version 2.0, January 2004", "END OF TERMS AND CONDITIONS")) {
            assertTrue("Apache-2.0 text lacks \"$part\"", part in content)
        }
    }

    @Test
    fun `every named license has a text`() {
        for (library in libraries) {
            for (id in licenseIds(library)) {
                val license = licenses.optJSONObject(id) ?: throw AssertionError("${library.getString("uniqueId")}: license $id is not in licenses")
                assertTrue("license $id has no text", license.optString("content").isNotBlank())
            }
        }
    }

    @Test
    fun `the Material Symbols entry is there`() {
        val entry = libraries.singleOrNull { it.getString("uniqueId") == "material-symbols" }
            ?: throw AssertionError("the manual entry material-symbols is missing")
        assertEquals("Material Symbols", entry.getString("name"))
        assertEquals(listOf("Apache-2.0"), licenseIds(entry))
    }

    @Test
    fun `the Public Suffix List entry is there`() {
        val entry = libraries.singleOrNull { it.getString("uniqueId") == "public-suffix-list" }
            ?: throw AssertionError("the manual entry public-suffix-list is missing")
        assertEquals("Public Suffix List", entry.getString("name"))
        assertEquals(listOf("MPL-2.0"), licenseIds(entry))
        val content = licenses.getJSONObject("MPL-2.0").getString("content")
        for (part in listOf("Mozilla Public License Version 2.0", "Exhibit B")) {
            assertTrue("MPL-2.0 text lacks \"$part\"", part in content)
        }
        val mpl = licenses.getJSONObject("MPL-2.0").getString("name")
        assertTrue("the MPL-2.0 text is not shown once without a component", info.texts.single { it.name == mpl }.component == null)
    }

    @Test
    fun `KeltKey's license is the repository's MIT LICENSE`() {
        val copied = File(licenseTextsDir, "keltkey_license.txt").readBytes()
        val original = File("../LICENSE").readBytes()
        assertTrue("keltkey_license.txt differs from LICENSE", copied.contentEquals(original))
        val text = copied.toString(Charsets.UTF_8)
        assertTrue(text.startsWith("MIT License"))
        assertTrue("Copyright (c) 2026 Joachim Keltsch" in text)
    }

    @Test
    fun `every part naming a license with its own copyright line has its original license file`() {
        for (library in libraries) {
            val uniqueId = library.getString("uniqueId")
            for (id in licenseIds(library).filter(::hasOwnCopyrightLine)) {
                val own = originals.filter { it.getString("uniqueId") == uniqueId && it.getString("licenseId") == id }
                if (uniqueId to id == EXEMPT_FROM_ORIGINAL_FILE) {
                    assertTrue("$uniqueId has an original $id file, but is exempt", own.isEmpty())
                    continue
                }
                assertTrue("$uniqueId names $id but has no original license file", own.isNotEmpty())
                for (entry in own) {
                    assertTrue("${entry.getString("path")} of $uniqueId is no $id text", isLicenseText(id, entry.getString("content").toByteArray()))
                }
            }
        }
        for (entry in originals) {
            val uniqueId = entry.getString("uniqueId")
            val library = libraries.singleOrNull { it.getString("uniqueId") == uniqueId }
                ?: throw AssertionError("original license file of $uniqueId belongs to no listed part")
            assertTrue("$uniqueId does not name ${entry.getString("licenseId")}", entry.getString("licenseId") in licenseIds(library))
        }
    }

    @Test
    fun `every license text other than the generic ones is labelled with exactly one component`() {
        val genericNames = GENERIC_LICENSE_IDS.map { licenses.getJSONObject(it).getString("name") }.toSet()
        val componentNames = COMPONENT_LICENSES.map(ComponentLicense::name).toSet()
        for (text in info.texts) {
            if (text.component == null) {
                assertTrue("license text \"${text.name}\" belongs to no component; label it in COMPONENT_LICENSES", text.name in genericNames)
                continue
            }
            val named = info.parts.filter { it.name == text.component }
            assertEquals("component \"${text.component}\" is not exactly one part", 1, named.size)
            val part = named.single()
            assertTrue("${text.component} does not name ${text.name}", text.name in part.licenseNames)
            if (text.component in componentNames) {
                val others = info.parts.filter { text.name in it.licenseNames }.map { it.name }
                assertEquals("${text.name} is named by other parts than ${text.component}", listOf(text.component), others)
            } else {
                val own = originals.filter { it.getString("uniqueId") == part.uniqueId }.map { it.getString("content") }
                assertTrue("${text.name} · ${text.component} is not an original license file of ${part.uniqueId}", text.content in own)
            }
        }
        val bsd = licenses.getJSONObject("BSD-3-Clause").getString("name")
        assertTrue(info.texts.any { it.name == bsd && it.component == "libyuv (in Camera Core)" })
        assertEquals(LicensedPart("libyuv", "libyuv (in Camera Core)", null, listOf(bsd)), info.parts.single { it.uniqueId == "libyuv" })
        val cameraCore = info.parts.single { it.uniqueId == "androidx.camera:camera-core" }
        assertTrue("Camera Core still names $bsd", bsd !in cameraCore.licenseNames)
        assertTrue("no part Material Symbols", info.parts.any { it.name == "Material Symbols" })
        assertTrue("KeltKey has a component line", info.parts.none { it.name == "KeltKey" })
    }

    @Test
    fun `the generic texts of MIT and BSD licenses are never shown`() {
        val mit = JSONObject(File("aboutlibraries/licenses/MIT.json").readText())
        assertEquals("MIT", mit.getString("hash"))
        assertEquals("MIT", mit.getString("spdxId"))
        assertEquals("MIT License", mit.getString("name"))
        val generic = mit.getString("content")
        assertTrue(generic.startsWith("MIT License"))
        assertTrue("Copyright (c) <year> <copyright holders>" in generic)
        assertTrue("the generic MIT text is shown", info.texts.none { it.content == generic })
        val ownNames = licenses.keys().asSequence().filter(::hasOwnCopyrightLine).map { licenses.getJSONObject(it).getString("name") }.toSet()
        for (text in info.texts) {
            assertTrue("\"${text.name}\" is shown without a component", text.component != null || text.name !in ownNames)
        }
        val libyuvText = licenses.getJSONObject("BSD-3-Clause").getString("content")
        assertEquals(listOf("libyuv (in Camera Core)"), info.texts.filter { it.content == libyuvText }.map { it.component })
    }

    @Test
    fun `no AboutLibraries artifact is listed`() {
        assertEquals(emptyList<String>(), uniqueIds.filter { it.startsWith("com.mikepenz") })
    }

    @Test
    fun `every notice belongs to a listed part and has a text`() {
        val noticesJson = File(licenseTextsDir, "third_party_notices.json").readText()
        parseLicenseInfo(aboutLibrariesFile.readText(), noticesJson, originalsJson)
        val notices = JSONObject(noticesJson).getJSONArray("notices")
        for (i in 0 until notices.length()) {
            val notice = notices.getJSONObject(i)
            val id = notice.getString("uniqueId")
            val listed = id in uniqueIds || id.removeSuffix("-android") in uniqueIds || id.removeSuffix("-jvm") in uniqueIds
            assertTrue("notice of $id belongs to no listed part", listed)
            assertTrue("notice of $id is blank", notice.getString("content").isNotBlank())
        }
    }

    /** The `[libraries]` table of libs.versions.toml as alias → "group:name". */
    private fun libraryCoordinates(toml: String): Map<String, String> {
        val section = toml.substringAfter("[libraries]").substringBefore("\n[")
        val line = Regex("""^([A-Za-z0-9_-]+)\s*=\s*\{(.*)}\s*$""", RegexOption.MULTILINE)
        return line.findAll(section).associate { m ->
            val fields = m.groupValues[2]
            val group = Regex("""group\s*=\s*"([^"]+)"""").find(fields)?.groupValues?.get(1)
            val name = Regex("""name\s*=\s*"([^"]+)"""").find(fields)?.groupValues?.get(1)
            m.groupValues[1] to "$group:$name"
        }
    }
}
