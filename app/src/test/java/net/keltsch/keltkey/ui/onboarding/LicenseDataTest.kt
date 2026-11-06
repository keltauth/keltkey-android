package net.keltsch.keltkey.ui.onboarding

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the release variant's generated license data (setup-settings-info-tabs T20, §9.3, §10): every
 * shipped `implementation` dependency is listed, every named license has its text, the Apache License 2.0
 * text, KeltKey's MIT text and the Material Symbols entry are there, every license text other than the
 * generic ones belongs to exactly one component named in its heading (T21: BSD-3-Clause comes from camera-core
 * and is shown as the libyuv line), no AboutLibraries artifact is listed, and every notice belongs to a listed part. The paths come from the
 * system properties set in app/build.gradle.kts; the unit tests run in the app module's directory.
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
    fun `KeltKey's license is the repository's MIT LICENSE`() {
        val copied = File(licenseTextsDir, "keltkey_license.txt").readBytes()
        val original = File("../LICENSE").readBytes()
        assertTrue("keltkey_license.txt differs from LICENSE", copied.contentEquals(original))
        val text = copied.toString(Charsets.UTF_8)
        assertTrue(text.startsWith("MIT License"))
        assertTrue("Copyright (c) 2026 Joachim Keltsch" in text)
    }

    @Test
    fun `BSD-3-Clause is named only by camera-core in the generated data`() {
        // Its checked-in text carries libyuv's copyright line, which fits only camera-core (T21).
        val users = libraries.filter { "BSD-3-Clause" in licenseIds(it) }.map { it.getString("uniqueId") }
        assertEquals(listOf("androidx.camera:camera-core"), users)
    }

    @Test
    fun `every license text other than the generic ones is labelled with exactly one component`() {
        val info = parseLicenseInfo(aboutLibrariesFile.readText(), File(licenseTextsDir, "third_party_notices.json").readText())
        val genericNames = GENERIC_LICENSE_IDS.map { licenses.getJSONObject(it).getString("name") }.toSet()
        for (text in info.texts) {
            if (text.component == null) {
                assertTrue("license text \"${text.name}\" belongs to no component; label it in COMPONENT_LICENSES", text.name in genericNames)
                continue
            }
            val named = info.parts.filter { it.name == text.component }
            assertEquals("component \"${text.component}\" is not exactly one part", 1, named.size)
            assertTrue("${text.component} does not name ${text.name}", text.name in named.single().licenseNames)
            val others = info.parts.filter { text.name in it.licenseNames }.map { it.name }
            assertEquals("${text.name} is named by other parts than ${text.component}", listOf(text.component), others)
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
    fun `no AboutLibraries artifact is listed`() {
        assertEquals(emptyList<String>(), uniqueIds.filter { it.startsWith("com.mikepenz") })
    }

    @Test
    fun `every notice belongs to a listed part and has a text`() {
        val noticesJson = File(licenseTextsDir, "third_party_notices.json").readText()
        parseLicenseInfo(aboutLibrariesFile.readText(), noticesJson)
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
