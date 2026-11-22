package app.keltkey.ui.onboarding

import app.keltkey.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The layout data of the app privacy policy (app-privacy-policy §7): the display order is the website's (§2.2),
 * [POLICY_TEXT_IDS] holds exactly the texts the section shows (§2.1), and only `values-de-rDE` makes the
 * comparison of T6 hide the button and the AI notice (M8).
 */
class PrivacyPolicyTest {

    private val res = File("src/main/res")
    private val registryFile = File("../i18n/LANGUAGES.md")

    /** The 54 shown texts in display order: §2.1 items 2–4 without `app_privacy_notice_binding_show`. */
    private val shownKeys = listOf(
        "info_privacy_heading",
        "app_privacy_notice_binding_start",
        "app_privacy_notice_binding_link",
        "app_privacy_notice_binding_end",
        "app_privacy_notice_ai",
        "app_privacy_intro",
        "app_privacy_responsible_heading",
        "app_privacy_responsible",
        "app_privacy_short_heading",
        "app_privacy_short",
        "app_privacy_phone_heading",
        "app_privacy_phone_only",
        "app_privacy_phone_chip",
        "app_privacy_phone_passkeys_heading",
        "app_privacy_phone_passkeys",
        "app_privacy_phone_codes_heading",
        "app_privacy_phone_codes",
        "app_privacy_phone_settings_heading",
        "app_privacy_phone_settings",
        "app_privacy_phone_deletion_heading",
        "app_privacy_phone_backup",
        "app_privacy_phone_trash",
        "app_privacy_network_heading",
        "app_privacy_network_intro",
        "app_privacy_network_icons_heading",
        "app_privacy_network_icons",
        "app_privacy_network_icons_tap",
        "app_privacy_network_icons_list",
        "app_privacy_network_icons_code",
        "app_privacy_network_icons_where",
        "app_privacy_network_assetlinks_heading",
        "app_privacy_network_assetlinks",
        "app_privacy_passkeys_heading",
        "app_privacy_passkeys_key",
        "app_privacy_passkeys_counter",
        "app_privacy_attestation_heading",
        "app_privacy_attestation_chain",
        "app_privacy_attestation_linkable",
        "app_privacy_android_heading",
        "app_privacy_android",
        "app_privacy_secrets_heading",
        "app_privacy_secrets_never",
        "app_privacy_secrets_clipboard",
        "app_privacy_secrets_screenshots",
        "app_privacy_camera_heading",
        "app_privacy_camera",
        "app_privacy_log_heading",
        "app_privacy_log",
        "app_privacy_controller_heading",
        "app_privacy_controller_developer",
        "app_privacy_controller_self",
        "app_privacy_controller_org",
        "app_privacy_changes_heading",
        "app_privacy_updated",
    )

    private fun id(name: String): Int = R.string::class.java.getField(name).getInt(null)

    @Test
    fun sectionsFollowTheWebsiteOrder() {
        val flattened = listOf(R.string.app_privacy_intro) +
            POLICY_SECTIONS.flatMap { section -> listOf(section.heading) + section.texts.map { it.id } }
        assertEquals(shownKeys.drop(shownKeys.indexOf("app_privacy_intro")).map(::id), flattened)
        val texts = POLICY_SECTIONS.flatMap { it.texts }
        assertEquals(
            listOf(
                R.string.app_privacy_phone_passkeys_heading,
                R.string.app_privacy_phone_codes_heading,
                R.string.app_privacy_phone_settings_heading,
                R.string.app_privacy_phone_deletion_heading,
                R.string.app_privacy_network_icons_heading,
                R.string.app_privacy_network_assetlinks_heading,
                R.string.app_privacy_attestation_heading,
                R.string.app_privacy_android_heading,
                R.string.app_privacy_camera_heading,
            ),
            texts.filter { it.style == PolicyStyle.SUBHEADING }.map { it.id },
        )
        assertEquals(
            listOf(
                R.string.app_privacy_network_icons_tap,
                R.string.app_privacy_network_icons_list,
                R.string.app_privacy_network_icons_code,
            ),
            texts.filter { it.style == PolicyStyle.LIST_ITEM }.map { it.id },
        )
        assertEquals(listOf(R.string.app_privacy_updated), texts.filter { it.style == PolicyStyle.UPDATED }.map { it.id })
    }

    @Test
    fun policyTextIdsAreTheShownTexts() {
        assertEquals(54, shownKeys.size)
        assertEquals(shownKeys.map(::id), POLICY_TEXT_IDS)
    }

    @Test
    fun onlyTheGermanFolderMatchesTheGermanTexts() {
        val german = shownTexts("values-de-rDE")
        val folders = registeredFolders()
        assertTrue("${registryFile.path}: values-de-rDE not registered", "values-de-rDE" in folders)
        val matching = folders.filter { shownTexts(it) == german }
        assertEquals(listOf("values-de-rDE"), matching)
    }

    /**
     * The list under *Site icons* (network-on-request T20, §8.3): in `values/` and every registered folder the lead-in,
     * the three items and the closing paragraph are present, not blank and hold no `\n` escape; no item starts with a
     * list marker or ends in final punctuation (a closing bracket or quotation mark is allowed), because the app draws
     * the marker and the closing sentence is a paragraph of its own. In English and German the closing paragraph
     * opens with its scope.
     */
    @Test
    fun iconListItemsInEveryFolder() {
        val keys = listOf(
            "app_privacy_network_icons",
            "app_privacy_network_icons_tap",
            "app_privacy_network_icons_list",
            "app_privacy_network_icons_code",
            "app_privacy_network_icons_where",
        )
        val items = keys.subList(1, 4)
        for (folder in listOf("values") + registeredFolders()) {
            val texts = strings(folder)
            for (key in keys) {
                val text = texts[key] ?: throw AssertionError("$folder: missing $key")
                assertTrue("$folder: $key is blank", text.isNotBlank())
                assertTrue("$folder: $key holds a \\n escape", "\\n" !in text)
            }
            for (key in items) {
                val text = texts.getValue(key).trim()
                assertTrue("$folder: $key starts with a list marker", LIST_MARKERS.none { text.startsWith(it) })
                assertTrue("$folder: $key ends in final punctuation", text.last() !in FINAL_PUNCTUATION)
            }
        }
        for ((folder, scope) in listOf("values" to "In each of these cases,", "values-de-rDE" to "In jedem dieser F\u00e4lle")) {
            val text = strings(folder).getValue("app_privacy_network_icons_where")
            assertTrue("$folder: app_privacy_network_icons_where opens with \"$scope\"", text.startsWith(scope))
        }
    }

    /**
     * The developer sentence is a template filled by the build (signed-build-policy M14), the stub names nobody and
     * links nowhere (M4), and the build line keeps its placeholder (M18): in `values/` and every registered folder.
     */
    @Test
    fun developerSentenceStubAndBuildLineInEveryFolder() {
        for (folder in listOf("values") + registeredFolders()) {
            val texts = rawStrings(folder)                     // as written, so that markup such as <a href> counts
            val responsible = texts["app_privacy_responsible"] ?: throw AssertionError("$folder: missing app_privacy_responsible")
            for (placeholder in listOf("%1\$s", "%2\$s")) {
                assertEquals("$folder: app_privacy_responsible holds $placeholder once", 1, responsible.split(placeholder).size - 1)
            }
            assertTrue("$folder: app_privacy_responsible ends with %2\$s", responsible.endsWith("%2\$s"))
            for (forbidden in listOf("<a", "mailto:", "Joachim", "keltkey.app")) {
                assertTrue("$folder: app_privacy_responsible holds \"$forbidden\"", forbidden !in responsible)
            }
            val stub = texts["app_privacy_stub"] ?: throw AssertionError("$folder: missing app_privacy_stub")
            assertTrue("$folder: app_privacy_stub is blank", stub.isNotBlank())
            for (forbidden in listOf("%", "<", "@", "://", "www.", ".app", "Joachim")) {
                assertTrue("$folder: app_privacy_stub holds \"$forbidden\"", forbidden !in stub)
            }
            val build = texts["info_build"] ?: throw AssertionError("$folder: missing info_build")
            assertEquals("$folder: info_build holds %1\$s once", 1, build.split("%1\$s").size - 1)
        }
    }

    /** The XML text content of [shownKeys] in [folder]'s `strings.xml`, in that order. */
    private fun shownTexts(folder: String): List<String> {
        val texts = strings(folder)
        return shownKeys.map { texts[it] ?: throw AssertionError("$folder/strings.xml: missing $it") }
    }

    /** The XML text content of every `<string>` in [folder]'s `strings.xml`, by name; escapes stay as written. */
    private fun strings(folder: String): Map<String, String> {
        val file = File(res, "$folder/strings.xml")
        if (!file.isFile) fail("missing file ${file.path}")
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            isExpandEntityReferences = false
        }
        val nodes = factory.newDocumentBuilder().parse(file).getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) as Element }.associate { it.getAttribute("name") to it.textContent }
    }

    private companion object {
        val LIST_MARKERS = listOf("\u2013", "-", "\u2022", "\u00b7", "*", "\u30fb")

        /** Final punctuation of design §8.3, the one definition of the rule. */
        val FINAL_PUNCTUATION = (".,;:!?\u2026\u3002\u3001\uff0c\uff1b\uff1a\uff0e\uff01\uff1f" +
            "\u060c\u061b\u06d4\u00b7\u0387").toSet()
    }

    /** The content of every `<string>` in [folder]'s `strings.xml` as written in the file, markup included, by name. */
    private fun rawStrings(folder: String): Map<String, String> {
        val file = File(res, "$folder/strings.xml")
        if (!file.isFile) fail("missing file ${file.path}")
        return Regex("""<string name="([a-z0-9_]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(file.readText()).associate { it.groupValues[1] to it.groupValues[2] }
    }

    /** The backticked first cells of `## Catalog folders` in `i18n/LANGUAGES.md`, such as `values-de-rDE/`. */
    private fun registeredFolders(): List<String> {
        if (!registryFile.isFile) fail("missing file ${registryFile.path}")
        val lines = registryFile.readLines()
        val start = lines.indexOfFirst { it.trim() == "## Catalog folders" }
        if (start < 0) fail("${registryFile.path}: missing section \"## Catalog folders\"")
        val rest = lines.drop(start + 1)
        val end = rest.indexOfFirst { it.startsWith("## ") }.let { if (it < 0) rest.size else it }
        val folders = rest.take(end).mapNotNull { line ->
            Regex("""^\|\s*`(values[^`]*?)/?`\s*\|""").find(line)?.groupValues?.get(1)
        }
        assertEquals("${registryFile.path}: catalog folders", 35, folders.size)
        return folders
    }
}
