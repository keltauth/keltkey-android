package app.keltkey.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Keeps the message catalog (`i18n/TRANSLATION_KEYS.md`), the language registry (`i18n/LANGUAGES.md`),
 * the catalog folders and `locales_config.xml` in step with `values/strings.xml` (i18n design §7.2, T4).
 * Lint covers missing and extra keys of a catalog folder; only this test reads the Markdown files and
 * fails on a non-translatable key in a catalog folder. Rules: `.kiro/steering/keltkey-i18n.md`.
 */
private const val CREATE_ENTRY_DESCRIPTION_MAX = 300

/**
 * Android's legacy language codes, by the BCP-47 code they stand for. `ResourcesImpl.adjustLanguageTag` rewrites
 * a requested `he`, `id` or `yi` to `iw`, `in` or `ji` before resource matching, so the folder uses the legacy code
 * (`values-iw-rIL`) and the tag the BCP-47 code (`he-IL`). A folder named with the BCP-47 code is never used.
 */
private val LEGACY_LANGUAGE = mapOf("iw" to "he", "in" to "id", "ji" to "yi")

/** Languages written as one standard across their regions, whose folder has no region (as AOSP's `values-ar`). */
private val REGIONLESS_LANGUAGES = setOf("ar")

class TranslationCatalogTest {

    private class Res(val kind: String, val translatable: Boolean, val text: String, val items: Map<String, String>)

    private class Row(val key: String, val cells: List<String>)

    private val res = File("src/main/res")
    private val catalogFile = File("../i18n/TRANSLATION_KEYS.md")
    private val registryFile = File("../i18n/LANGUAGES.md")

    private val english by lazy { resources(File(res, "values/strings.xml")) }
    private val translatable by lazy { english.filterValues { it.translatable } }
    private val catalog by lazy { lines(catalogFile) }
    private val registry by lazy { tableRows(section(lines(registryFile), "## Catalog folders")) }

    // --- Catalog

    @Test
    fun catalogListsExactlyTheTranslatableKeys() {
        assertSameKeys("${catalogFile.path} ## Messages", translatable.keys, messages().map { it.key })
    }

    @Test
    fun catalogListsExactlyTheNonTranslatableKeys() {
        val rows = nonTranslatable()
        assertSameKeys(
            "${catalogFile.path} ## Non-translatable keys",
            english.filterValues { !it.translatable }.keys,
            rows.map { it.key },
        )
        val noReason = rows.filter { it.cells.getOrElse(2) { "" }.isEmpty() }.map { it.key }.sorted()
        assertTrue("${catalogFile.path}: non-translatable keys without a reason $noReason", noReason.isEmpty())
    }

    @Test
    fun catalogTextsMatchTheResources() {
        val differing = (messages() + nonTranslatable()).mapNotNull { row ->
            val r = english[row.key] ?: return@mapNotNull null
            val written = unbacktick(row.cells.getOrElse(1) { "" })
            val expected = if (r.kind == "plurals") {
                r.items.entries.joinToString("<br>") { (q, t) -> "$q: $t" }
            } else {
                r.text
            }
            if (written == expected) null else "${row.key}: catalog \"$written\", resource \"$expected\""
        }.sorted()
        assertTrue(
            "${catalogFile.path}: English text differs from values/strings.xml:\n" + differing.joinToString("\n"),
            differing.isEmpty(),
        )
    }

    @Test
    fun countLineMatchesTheResources() {
        val pattern = Regex(
            """Currently (\d+) translatable keys \((\d+) `<string>`, (\d+) `<plurals>`\) and (\d+) non-translatable keys\.""",
        )
        val line = catalog.firstNotNullOfOrNull { pattern.find(it) }
            ?: throw AssertionError("${catalogFile.path}: missing the count line")
        val (all, strings, plurals, fixed) = line.destructured
        val expected = listOf(
            translatable.size,
            translatable.count { it.value.kind == "string" },
            translatable.count { it.value.kind == "plurals" },
            english.size - translatable.size,
        )
        assertEquals("${catalogFile.path}: count line", expected, listOf(all, strings, plurals, fixed).map(String::toInt))
    }

    // --- Catalog folders

    @Test
    fun everyRegisteredFolderHasExactlyTheTranslatableKeys() {
        for (folder in registeredFolders() - "values") {
            val file = File(res, "$folder/strings.xml")
            val keys = resources(file)
            assertSameKeys(file.path, translatable.keys, keys.keys.toList())
            val kinds = keys.filter { (k, v) -> translatable[k]?.let { it.kind != v.kind } == true }.keys.sorted()
            assertTrue("${file.path}: string/plurals kind differs from values/ for $kinds", kinds.isEmpty())
        }
    }

    @Test
    fun everyStringsFolderIsRegistered() {
        val existing = res.listFiles().orEmpty()
            .filter { it.isDirectory && it.name.startsWith("values") && File(it, "strings.xml").isFile }
            .map { it.name }.toSet()
        val registered = registeredFolders()
        assertTrue(
            "${registryFile.path}: folders with a strings.xml but no registry row ${(existing - registered).sorted()}; " +
                "registry rows without a folder ${(registered - existing).sorted()}",
            existing == registered,
        )
    }

    @Test
    fun folderAndTagAgree() {
        val wrong = registry.mapNotNull { row ->
            val folder = folderOf(row)
            val tag = unbacktick(row.cells.getOrElse(1) { "" })
            if (tagOf(folder) == tag) null else "$folder ↔ $tag (expected ${tagOf(folder)})"
        }.sorted()
        assertTrue("${registryFile.path}: folder and BCP-47 tag disagree $wrong", wrong.isEmpty())
    }

    @Test
    fun translationsKeepThePlaceholders() {
        val wrong = mutableListOf<String>()
        for (folder in registeredFolders() - "values") {
            for ((key, r) in resources(File(res, "$folder/strings.xml"))) {
                val en = translatable[key] ?: continue
                if (r.kind == "plurals") {
                    val other = placeholders(en.items["other"].orEmpty())
                    if (placeholders(r.items["other"].orEmpty()) != other) wrong += "$folder/$key[other]"
                    r.items.filterKeys { it != "other" }.forEach { (q, t) ->
                        if (!other.containsAll(placeholders(t))) wrong += "$folder/$key[$q]"
                    }
                } else if (placeholders(r.text) != placeholders(en.text)) {
                    wrong += "$folder/$key"
                }
            }
        }
        assertTrue("placeholders differ from values/strings.xml ${wrong.sorted()}", wrong.isEmpty())
    }

    /**
     * `CreateEntry.Builder.setDescription` throws `IllegalArgumentException` for more than 300 characters, which
     * would make every passkey creation fail in that language. Measured like Android does: the resource text after
     * unescaping, in UTF-16 chars (`CharSequence.length`).
     */
    @Test
    fun createEntryDescriptionFitsAndroidLimitInEveryFolder() {
        val tooLong = registeredFolders().mapNotNull { folder ->
            val text = resources(File(res, "$folder/strings.xml"))["create_entry_description"]?.text
                ?: return@mapNotNull "$folder: missing"
            if (text.length > CREATE_ENTRY_DESCRIPTION_MAX) "$folder: ${text.length}" else null
        }
        assertTrue("create_entry_description exceeds $CREATE_ENTRY_DESCRIPTION_MAX characters: $tooLong", tooLong.isEmpty())
    }

    @Test
    fun localesConfigIsWellFormedAndCoversTheRegistry() {
        val file = File(res, "xml/locales_config.xml")
        val tags = elements(file, "locale").map { it.getAttribute("android:name") }
        val malformed = tags.filter { t ->
            val locale = Locale.forLanguageTag(t)
            locale.language.isEmpty() || locale.toLanguageTag() != t
        }
        assertTrue("${file.path}: malformed tags $malformed", malformed.isEmpty())
        val missing = registry.map { unbacktick(it.cells.getOrElse(1) { "" }) }.filter { it !in tags }.sorted()
        assertTrue("${file.path} lacks the registry tags $missing", missing.isEmpty())
    }

    // --- Parsing

    private fun requireFile(file: File): File {
        if (!file.isFile) fail("missing file ${file.path}")
        return file
    }

    private fun elements(file: File, tag: String): List<Element> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            isExpandEntityReferences = false
        }
        val nodes = factory.newDocumentBuilder().parse(requireFile(file)).getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    private fun resources(file: File): Map<String, Res> {
        val out = linkedMapOf<String, Res>()
        val root = elements(file, "resources").single()
        val children = root.childNodes
        for (i in 0 until children.length) {
            val el = children.item(i) as? Element ?: continue
            if (el.tagName != "string" && el.tagName != "plurals") continue
            val items = linkedMapOf<String, String>()
            if (el.tagName == "plurals") {
                val list = el.getElementsByTagName("item")
                for (j in 0 until list.length) {
                    val item = list.item(j) as Element
                    items[item.getAttribute("quantity")] = normalize(item.textContent)
                }
            }
            out[el.getAttribute("name")] = Res(
                kind = el.tagName,
                translatable = el.getAttribute("translatable") != "false",
                text = if (el.tagName == "string") normalize(el.textContent) else "",
                items = items,
            )
        }
        return out
    }

    /** Resource text in the catalog notation (design §6.2): Android escapes removed, `\n` kept as written. */
    private fun normalize(raw: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length && raw[i + 1] in "'\"\\@?") {
                sb.append(raw[i + 1])
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString().trim()
    }

    private fun lines(file: File) = requireFile(file).readLines()

    /** The lines from [heading] (a `## ` heading, its `###` subsections included) up to the next `## ` heading. */
    private fun section(lines: List<String>, heading: String): List<String> {
        val start = lines.indexOfFirst { it.trim() == heading }
        if (start < 0) fail("missing section \"$heading\"")
        val rest = lines.drop(start + 1)
        val end = rest.indexOfFirst { it.startsWith("## ") }.let { if (it < 0) rest.size else it }
        return rest.take(end)
    }

    /** Table rows whose first cell is a backticked name; cells split on unescaped `|`, trimmed, `\|` unescaped. */
    private fun tableRows(lines: List<String>): List<Row> = lines.mapNotNull { line ->
        if (!line.startsWith("|")) return@mapNotNull null
        val cells = line.trim().removePrefix("|").removeSuffix("|")
            .split(Regex("""(?<!\\)\|""")).map { it.trim().replace("\\|", "|") }
        val first = cells.first()
        if (first.length < 3 || !first.startsWith("`") || !first.endsWith("`")) null else Row(unbacktick(first), cells)
    }

    private fun messages() = tableRows(section(catalog, "## Messages"))

    private fun nonTranslatable() = tableRows(section(catalog, "## Non-translatable keys"))

    private fun unbacktick(cell: String) =
        if (cell.length >= 2 && cell.startsWith("`") && cell.endsWith("`")) cell.substring(1, cell.length - 1) else cell

    private fun folderOf(row: Row) = row.key.removeSuffix("/")

    private fun registeredFolders() = registry.map(::folderOf).toSet()

    /**
     * The BCP-47 tag of a catalog folder, or `"?"` for a folder Android would never use. A folder's language is
     * written in Android's legacy code where one exists ([LEGACY_LANGUAGE]); a folder without a region is accepted
     * only for [REGIONLESS_LANGUAGES].
     */
    private fun tagOf(folder: String): String {
        if (folder == "values") return "en-US"
        val subtags = if (folder.startsWith("values-b+")) {
            folder.removePrefix("values-b+").split('+')
        } else {
            val m = Regex("""values-([a-z]{2,3})(?:-r([A-Z]{2}|\d{3}))?""").matchEntire(folder) ?: return "?"
            val (language, region) = m.destructured
            if (region.isEmpty() && language !in REGIONLESS_LANGUAGES) return "?"
            listOf(language, region).filter { it.isNotEmpty() }
        }
        val language = subtags.first()
        if (language in LEGACY_LANGUAGE.values) return "?"
        return (listOf(LEGACY_LANGUAGE[language] ?: language) + subtags.drop(1)).joinToString("-")
    }

    private fun placeholders(text: String): Set<String> =
        Regex("""%(\d+\$)?[-#+ 0,(]*\d*(\.\d+)?[a-zA-Z]""").findAll(text.replace("%%", "")).map { it.value }.toSet()

    private fun assertSameKeys(where: String, expected: Collection<String>, actual: List<String>) {
        val duplicates = actual.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.sorted()
        val missing = (expected.toSet() - actual.toSet()).sorted()
        val extra = (actual.toSet() - expected.toSet()).sorted()
        assertEquals(
            "$where lacks $missing; has extra $extra; duplicates $duplicates",
            Triple(emptyList<String>(), emptyList<String>(), emptyList<String>()),
            Triple(missing, extra, duplicates),
        )
    }
}
