package app.keltkey.webauthn

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.UUID

class AuthenticatorDataTest {
    private val rpId = "webauthn.io"
    private val credId = ByteArray(32) { it.toByte() }
    private val cose = CoseKey.ec2P256(ByteArray(32) { 1 }, ByteArray(32) { 2 })
    private fun attested() = AttestedCredentialData(WebAuthn.AAGUID_BYTES, credId, cose)

    @Test
    fun rpIdHashIsSha256OfUtf8() {
        assertArrayEquals(sha256("webauthn.io".toByteArray(Charsets.UTF_8)), AuthenticatorData.rpIdHash(rpId))
    }

    @Test
    fun getLayout() {
        val ad = AuthenticatorData.build(rpId, true, true, 0x01020304, null)
        assertEquals(37, ad.size)
        assertArrayEquals(AuthenticatorData.rpIdHash(rpId), ad.copyOfRange(0, 32))
        val flags = ad[32].toInt() and 0xFF
        assertEquals(0x05, flags)
        assertEquals(0, flags and 0x18) // BE and BS never set
        assertEquals("01020304", ad.copyOfRange(33, 37).hex())
    }

    @Test
    fun createLayout() {
        val ad = AuthenticatorData.build(rpId, true, true, 0, attested())
        val flags = ad[32].toInt() and 0xFF
        assertEquals(0x45, flags)
        assertEquals(0, flags and 0x18) // BE and BS never set
        assertEquals("00000000", ad.copyOfRange(33, 37).hex())
        assertArrayEquals(WebAuthn.AAGUID_BYTES, ad.copyOfRange(37, 53))
        assertEquals("0020", ad.copyOfRange(53, 55).hex())
        assertArrayEquals(credId, ad.copyOfRange(55, 87))
        assertArrayEquals(cose, ad.copyOfRange(87, ad.size))
        assertEquals(37 + 16 + 2 + 32 + 77, ad.size)
    }

    @Test
    fun aaguidBytesMatchUuid() {
        assertEquals("a3b129e7c506463693aff263c305f1dd", WebAuthn.AAGUID_BYTES.hex())
    }

    /** insecure-build M4, T9: the insecure build's all-zero AAGUID is sixteen zero bytes. */
    @Test
    fun aaguidBytesOfTheAllZeroUuidAreSixteenZeroBytes() {
        assertArrayEquals(ByteArray(16), WebAuthn.aaguidBytes(UUID(0, 0)))
        assertArrayEquals(WebAuthn.AAGUID_BYTES, WebAuthn.aaguidBytes(WebAuthn.AAGUID))
    }

    @Test
    fun signCountOutOfRangeThrows() {
        assertThrows(IllegalArgumentException::class.java) { AuthenticatorData.build(rpId, true, true, -1, null) }
        assertThrows(IllegalArgumentException::class.java) { AuthenticatorData.build(rpId, true, true, 1L shl 32, null) }
    }
}
