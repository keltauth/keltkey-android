package app.keltkey.verification

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Test

/** The parser of a site's app list (app-check-on-use §3.3). */
class DigitalAssetLinksEntriesTest {

    private val upper = (0 until 32).joinToString(":") { "%02X".format(it) }
    private val lower = upper.lowercase()
    private val hex = upper.replace(":", "").lowercase()
    private val other = (0 until 32).joinToString(":") { "%02X".format(255 - it) }
    private val otherHex = other.replace(":", "").lowercase()

    private fun statement(
        pkg: String,
        vararg fingerprints: String,
        relation: String = "delegate_permission/common.handle_all_urls",
        namespace: String = "android_app",
    ) = """{"relation":["$relation"],"target":{"namespace":"$namespace","package_name":"$pkg",""" +
        """"sha256_cert_fingerprints":[${fingerprints.joinToString(",") { "\"$it\"" }}]}}"""

    @Test
    fun everyPairInColonFormIsCollectedLowercaseWithoutColons() {
        val json = "[${statement("com.example.app", upper, other)},${statement("com.example.second", lower)}]"
        assertEquals(
            setOf("com.example.app|$hex", "com.example.app|$otherHex", "com.example.second|$hex"),
            DigitalAssetLinks.entriesOf(json),
        )
    }

    @Test
    fun otherFingerprintFormsAreSkipped() {
        val colonless = hex
        val misplaced = hex.chunked(4).joinToString(":")
        val short = upper.substring(3)
        val long = "$upper:00"
        val json = "[${statement("com.example.app", colonless, misplaced, short, long, upper)}]"
        assertEquals(setOf("com.example.app|$hex"), DigitalAssetLinks.entriesOf(json))
    }

    @Test
    fun otherTargetsRelationsAndInvalidPackageNamesAreSkipped() {
        val json = "[" + listOf(
            statement("com.example.web", upper, namespace = "web"),
            statement("com.example.login", upper, relation = "delegate_permission/common.get_login_creds"),
            statement("com.example|bad", upper),
            statement("", upper),
            statement("com.example.app", upper),
        ).joinToString(",") + "]"
        assertEquals(setOf("com.example.app|$hex"), DigitalAssetLinks.entriesOf(json))
    }

    @Test
    fun includeStatementsAreNotFollowed() {
        val json = """[{"include":"https://other.example/.well-known/assetlinks.json"},${statement("com.example.app", upper)}]"""
        assertEquals(setOf("com.example.app|$hex"), DigitalAssetLinks.entriesOf(json))
    }

    @Test
    fun anEmptyArrayNamesNoApp() {
        assertEquals(emptySet<String>(), DigitalAssetLinks.entriesOf("[]"))
    }

    @Test(expected = JSONException::class)
    fun aBodyThatIsNotAnArrayThrows() {
        DigitalAssetLinks.entriesOf("""{"relation":[]}""")
    }
}
