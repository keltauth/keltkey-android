package net.keltsch.keltkey.data

import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.Node

/**
 * Pins the reference hash of the en_US condition text (store-accepted-condition-text M9, T8).
 *
 * Debug and release builds both format `welcome_confirm` with `product_name` ("KeltKey"), so one
 * constant covers both (setup-settings-info-tabs T14). Changing the en_US `welcome_confirm` or
 * `product_name` asks every user to accept again (store-accepted-condition-text M4). If this fails,
 * make sure that is intended, then update the constant to the value in the failure message.
 */
class ConditionReferenceHashPinTest {

    @Test
    fun theConditionTextIsPinned() {
        val template = resolve(string(MAIN_STRINGS, "welcome_confirm"))
        val productName = resolve(string(MAIN_STRINGS, "product_name"))
        val actual = conditionReferenceHash(String.format(Locale.US, template, productName))
        assertEquals("reference hash of the en_US welcome_confirm with product_name: $actual", REFERENCE_HASH, actual)
    }

    private fun string(file: File, name: String): Element {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            isExpandEntityReferences = false
        }
        val nodes = factory.newDocumentBuilder().parse(file).getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) as Element }.single { it.getAttribute("name") == name }
    }

    /** The text as aapt2 compiles an unquoted string; fails on syntax this test does not resolve. */
    private fun resolve(element: Element): String {
        val children = element.childNodes
        if ((0 until children.length).any { children.item(it).nodeType == Node.ELEMENT_NODE }) unsupported()
        val raw = element.textContent
        val out = StringBuilder()
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            when {
                c == '\\' -> {
                    val next = raw.getOrNull(i + 1) ?: unsupported()
                    out.append(
                        when (next) {
                            '\'', '"', '\\', '@', '?' -> next
                            'n' -> '\n'
                            't' -> '\t'
                            else -> unsupported()
                        },
                    )
                    i += 2
                    continue
                }
                c == '"' -> unsupported()
                c.isWhitespace() -> {
                    out.append(' ')
                    while (i + 1 < raw.length && raw[i + 1].isWhitespace()) i++
                }
                else -> out.append(c)
            }
            i++
        }
        return out.toString().trim()
    }

    private fun unsupported(): Nothing =
        throw AssertionError("welcome_confirm uses resource syntax this test does not resolve; extend the test")

    private companion object {
        const val REFERENCE_HASH = "c8c7d88c47f2e750"

        // Relative to app/, the Gradle test working directory.
        val MAIN_STRINGS = File("src/main/res/values/strings.xml")
    }
}
