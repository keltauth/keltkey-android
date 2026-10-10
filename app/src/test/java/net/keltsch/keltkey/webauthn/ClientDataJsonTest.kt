package net.keltsch.keltkey.webauthn

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class ClientDataJsonTest {
    private val challenge = byteArrayOf(1, 2, 3) // "AQID"

    private fun build(origin: String, pkg: String? = null, type: String = ClientDataJson.TYPE_CREATE) =
        String(ClientDataJson.build(type, challenge, origin, pkg), Charsets.UTF_8)

    @Test
    fun createWithoutPackage() {
        assertEquals(
            """{"type":"webauthn.create","challenge":"AQID","origin":"https://example.com","crossOrigin":false}""",
            build("https://example.com"),
        )
    }

    @Test
    fun getWithAndroidPackageName() {
        assertEquals(
            """{"type":"webauthn.get","challenge":"AQID","origin":"android:apk-key-hash:abc","crossOrigin":false,""" +
                """"androidPackageName":"com.example.app"}""",
            build("android:apk-key-hash:abc", "com.example.app", ClientDataJson.TYPE_GET),
        )
    }

    @Test
    fun escaping() {
        assertEquals(""""a\"b"""", originOf(build("a\"b")))
        assertEquals(""""a\\b"""", originOf(build("a\\b")))
        assertEquals(""""a\u000ab"""", originOf(build("a\nb")))
        assertEquals(""""a\u001fb"""", originOf(build("a\u001fb")))
        assertEquals("\"\u00e9\uD83D\uDD11\"", originOf(build("\u00e9\uD83D\uDD11")))
        val bytes = ClientDataJson.build(ClientDataJson.TYPE_CREATE, challenge, "\u00e9", null)
        val s = String(bytes, Charsets.UTF_8)
        assertEquals(s.toByteArray(Charsets.UTF_8).size, bytes.size) // written as UTF-8
        assertEquals(true, bytes.toList().windowed(2).any { it == listOf(0xC3.toByte(), 0xA9.toByte()) })
    }

    @Test
    fun hashIsSha256() {
        val bytes = ClientDataJson.build(ClientDataJson.TYPE_GET, challenge, "https://example.com", null)
        assertArrayEquals(sha256(bytes), ClientDataJson.hash(bytes))
    }

    private fun originOf(json: String): String =
        json.substringAfter(""""origin":""").substringBefore(""","crossOrigin"""")
}
