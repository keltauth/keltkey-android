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

    /** The 47 shown texts in display order: §2.1 items 2–4 without `app_privacy_notice_binding_show`. */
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
        "app_privacy_network_assetlinks_heading",
        "app_privacy_network_assetlinks",
        "app_privacy_network_icons_heading",
        "app_privacy_network_icons",
        "app_privacy_network_site",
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
                R.string.app_privacy_network_assetlinks_heading,
                R.string.app_privacy_network_icons_heading,
                R.string.app_privacy_attestation_heading,
                R.string.app_privacy_android_heading,
                R.string.app_privacy_camera_heading,
            ),
            texts.filter { it.style == PolicyStyle.SUBHEADING }.map { it.id },
        )
        assertEquals(listOf(R.string.app_privacy_updated), texts.filter { it.style == PolicyStyle.UPDATED }.map { it.id })
    }

    @Test
    fun policyTextIdsAreTheShownTexts() {
        assertEquals(47, shownKeys.size)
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

    /** The XML text content of [shownKeys] in [folder]'s `strings.xml`, in that order. */
    private fun shownTexts(folder: String): List<String> {
        val file = File(res, "$folder/strings.xml")
        if (!file.isFile) fail("missing file ${file.path}")
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            isExpandEntityReferences = false
        }
        val nodes = factory.newDocumentBuilder().parse(file).getElementsByTagName("string")
        val texts = (0 until nodes.length).map { nodes.item(it) as Element }.associate { it.getAttribute("name") to it.textContent }
        return shownKeys.map { texts[it] ?: throw AssertionError("${file.path}: missing $it") }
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
