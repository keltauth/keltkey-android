package app.keltkey.verification

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Public Suffix List matcher (design §7, §9) on the bundled list and on synthetic lists: normal,
 * wildcard and exception rules, the implicit rule `*`, case, IDN rules in their A-label form, the
 * cases of the list's own tests/test_psl.txt, and that the list is read once, at its first use.
 */
class PublicSuffixListTest {

    @Test
    fun `the bundled list has both sections`() {
        val text = File("src/main/res/raw/public_suffix_list.dat").readText()
        assertTrue("// ===BEGIN ICANN DOMAINS===" in text)
        assertTrue("// ===BEGIN PRIVATE DOMAINS===" in text)
    }

    @Test
    fun `public suffixes of the bundled list`() {
        val suffixes = listOf(
            "com", "COM", "co.uk", "github.io", "GitHub.IO", "blogspot.com",
            "test.ck", "c.kobe.jp", // wildcards *.ck and *.kobe.jp
            "xn--55qx5d.cn", // 公司.cn
            "example", // an unlisted single label: the implicit rule *
        )
        for (domain in suffixes) assertTrue(domain, bundledPublicSuffixes.isPublicSuffix(domain))
    }

    @Test
    fun `registrable names of the bundled list`() {
        val names = listOf(
            "example.com", "login.example.com", "example.co.uk", "evil.github.io", "foo.blogspot.com",
            "www.ck", "city.kobe.jp", // exceptions !www.ck and !city.kobe.jp
            "b.c.kobe.jp", "www.city.kobe.jp", "b.test.ck", "www.www.ck",
            "xn--85x722f.xn--55qx5d.cn",
            "example.example", // an unlisted TLD
        )
        for (domain in names) assertFalse(domain, bundledPublicSuffixes.isPublicSuffix(domain))
    }

    /** The ASCII cases of tests/test_psl.txt: the name is a public suffix exactly when it has no registrable domain. */
    @Test
    fun `the cases of test_psl_txt`() {
        val cases = mapOf(
            "com" to true, "example.com" to false, "b.example.com" to false, "a.b.example.com" to false,
            "example" to true, "example.example" to false, "b.example.example" to false,
            "biz" to true, "domain.biz" to false, "b.domain.biz" to false,
            "uk.com" to true, "example.uk.com" to false, "b.example.uk.com" to false, "test.ac" to false,
            "mm" to true, "c.mm" to true, "b.c.mm" to false, "a.b.c.mm" to false,
            "jp" to true, "test.jp" to false, "www.test.jp" to false, "ac.jp" to true, "test.ac.jp" to false,
            "kyoto.jp" to true, "test.kyoto.jp" to false, "ide.kyoto.jp" to true, "b.ide.kyoto.jp" to false,
            "a.b.ide.kyoto.jp" to false, "c.kobe.jp" to true, "b.c.kobe.jp" to false, "a.b.c.kobe.jp" to false,
            "city.kobe.jp" to false, "www.city.kobe.jp" to false,
            "ck" to true, "test.ck" to true, "b.test.ck" to false, "a.b.test.ck" to false, "www.ck" to false, "www.www.ck" to false,
            "us" to true, "test.us" to false, "www.test.us" to false, "ak.us" to true, "test.ak.us" to false,
            "k12.ak.us" to true, "test.k12.ak.us" to false, "www.test.k12.ak.us" to false,
            "xn--85x722f.com.cn" to false, "xn--85x722f.xn--55qx5d.cn" to false, "www.xn--85x722f.xn--55qx5d.cn" to false,
            "shishi.xn--55qx5d.cn" to false, "xn--55qx5d.cn" to true,
            "xn--85x722f.xn--fiqs8s" to false, "shishi.xn--fiqs8s" to false, "xn--fiqs8s" to true,
        )
        for ((domain, expected) in cases) assertEquals(domain, expected, bundledPublicSuffixes.isPublicSuffix(domain))
    }

    @Test
    fun `every rule of the bundled list is read`() {
        assertEquals(emptyList<String>(), bundledPublicSuffixes.skippedRules)
    }

    @Test
    fun `an exception beats a wildcard and a longer rule`() {
        val list = PublicSuffixList { "*.x\n!a.x\nb.a.x\n" }
        assertTrue(list.isPublicSuffix("c.x"))
        assertFalse(list.isPublicSuffix("a.x"))
        assertFalse(list.isPublicSuffix("b.a.x"))
    }

    @Test
    fun `comments and text after the first whitespace are ignored`() {
        val list = PublicSuffixList { "// a.x\n  b.x trailing words\nc.x\tmore\n\n" }
        assertFalse(list.isPublicSuffix("a.x"))
        assertTrue(list.isPublicSuffix("b.x"))
        assertTrue(list.isPublicSuffix("c.x"))
        assertFalse(list.isPublicSuffix("trailing.b.x"))
        assertEquals(emptyList<String>(), list.skippedRules)
    }

    @Test
    fun `a wildcard elsewhere than the leftmost label and a wildcard exception are skipped`() {
        val list = PublicSuffixList { "a.*.x\n!*.y\n*x.z\nok.x\n" }
        assertEquals(listOf("a.*.x", "!*.y", "*x.z"), list.skippedRules)
        assertTrue(list.isPublicSuffix("ok.x"))
        assertFalse(list.isPublicSuffix("a.b.x"))
    }

    @Test
    fun `a Unicode rule matches its A-label form`() {
        val list = PublicSuffixList { "公司.cn\n*.ÖBB.at\n" }
        assertTrue(list.isPublicSuffix("xn--55qx5d.cn"))
        assertTrue(list.isPublicSuffix("a.xn--bb-eka.at"))
        assertFalse(list.isPublicSuffix("xn--85x722f.xn--55qx5d.cn"))
    }

    @Test
    fun `the list is read once, at its first use`() {
        var reads = 0
        val list = PublicSuffixList { reads++; "co.uk\n" }
        assertEquals(0, reads)
        assertTrue(list.isPublicSuffix("co.uk"))
        assertFalse(list.isPublicSuffix("example.co.uk"))
        assertTrue(list.isPublicSuffix("uk"))
        assertEquals(1, reads)
    }
}
