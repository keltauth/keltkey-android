package net.keltsch.keltkey.webauthn

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec

/**
 * Fixtures are self-signed EC P-256 certificates made once with the JDK keytool in /tmp (never in the repo):
 *
 * ```
 * KD=30340201640a01020201640a01020420000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f040030003000
 * keytool -genkeypair -keystore /tmp/kk.p12 -storetype PKCS12 -storepass changeit -alias leaf -keyalg EC \
 *   -groupname secp256r1 -dname CN=leaf -validity 36500 -ext "1.3.6.1.4.1.11129.2.1.17=$KD"
 * keytool -genkeypair -keystore /tmp/kk.p12 -storetype PKCS12 -storepass changeit -alias leafmalformed -keyalg EC \
 *   -groupname secp256r1 -dname CN=leaf -validity 36500 -ext "1.3.6.1.4.1.11129.2.1.17=3003020164"
 * keytool -genkeypair -keystore /tmp/kk.p12 -storetype PKCS12 -storepass changeit -alias root -keyalg EC \
 *   -groupname secp256r1 -dname CN=root -validity 36500
 * keytool -exportcert -keystore /tmp/kk.p12 -storepass changeit -alias <alias> | od -An -tx1 | tr -d ' \n'
 * rm /tmp/kk.p12
 * ```
 *
 * LEAF has a valid key description (version 100, levels 2/2, challenge 00..1f, empty uniqueId);
 * LEAF_MALFORMED has the truncated description `3003020164`; ROOT has no key description.
 */
class AndroidKeyAttestationTest {
    private val leaf = cert(LEAF)
    private val leafMalformed = cert(LEAF_MALFORMED)
    private val root = cert(ROOT)
    private val challenge = ByteArray(32) { it.toByte() }

    private fun cert(hexDer: String): X509Certificate =
        CertificateFactory.getInstance("X.509").generateCertificate(hex(hexDer).inputStream()) as X509Certificate

    private fun cose(c: X509Certificate) = CoseKey.ec2P256(c.publicKey as ECPublicKey)

    private fun reason(check: AndroidKeyCheck): AttestationFallback? = (check as? AndroidKeyCheck.Failed)?.reason

    @Test
    fun validChainIsOk() {
        val result = AndroidKeyAttestation.check(listOf(leaf, root), cose(leaf), challenge)
        assertTrue(result is AndroidKeyCheck.Ok)
        val x5c = (result as AndroidKeyCheck.Ok).x5c
        assertEquals(2, x5c.size)
        assertArrayEquals(leaf.encoded, x5c[0])
        assertArrayEquals(root.encoded, x5c[1])
    }

    @Test
    fun singleCertificateIsTooShort() {
        assertEquals(
            AttestationFallback.CHAIN_TOO_SHORT,
            reason(AndroidKeyAttestation.check(listOf(leaf), cose(leaf), challenge)),
        )
    }

    @Test
    fun otherCredentialKeyIsMismatch() {
        val other = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
            .generateKeyPair().public as ECPublicKey
        assertEquals(
            AttestationFallback.PUBLIC_KEY_MISMATCH,
            reason(AndroidKeyAttestation.check(listOf(leaf, root), CoseKey.ec2P256(other), challenge)),
        )
    }

    @Test
    fun leafWithoutExtensionIsMissing() {
        assertEquals(
            AttestationFallback.KEY_DESCRIPTION_MISSING,
            reason(AndroidKeyAttestation.check(listOf(root, leaf), cose(root), challenge)),
        )
    }

    @Test
    fun malformedExtensionIsInvalid() {
        assertEquals(
            AttestationFallback.KEY_DESCRIPTION_INVALID,
            reason(AndroidKeyAttestation.check(listOf(leafMalformed, root), cose(leafMalformed), challenge)),
        )
    }

    @Test
    fun wrongClientDataHashIsChallengeMismatch() {
        assertEquals(
            AttestationFallback.CHALLENGE_MISMATCH,
            reason(AndroidKeyAttestation.check(listOf(leaf, root), cose(leaf), ByteArray(32))),
        )
    }

    private fun kd(attLevel: Int = 2, kmLevel: Int = 2, ch: ByteArray = challenge, uniqueId: ByteArray = ByteArray(0)) =
        KeyDescription(100, attLevel, 100, kmLevel, ch, uniqueId)

    @Test
    fun softwareAttestationLevelIsRefused() {
        assertEquals(AttestationFallback.SOFTWARE_ATTESTATION, AndroidKeyAttestation.checkDescription(kd(attLevel = 0), challenge))
    }

    @Test
    fun softwareKeyMintLevelIsRefused() {
        assertEquals(AttestationFallback.SOFTWARE_ATTESTATION, AndroidKeyAttestation.checkDescription(kd(kmLevel = 0), challenge))
    }

    @Test
    fun mixedHardwareLevelsAreAccepted() {
        assertNull(AndroidKeyAttestation.checkDescription(kd(attLevel = 1, kmLevel = 2), challenge))
        assertNull(AndroidKeyAttestation.checkDescription(kd(attLevel = 2, kmLevel = 1), challenge))
        assertNull(AndroidKeyAttestation.checkDescription(kd(attLevel = 1, kmLevel = 1), challenge))
    }

    @Test
    fun uniqueIdIsRefused() {
        assertEquals(
            AttestationFallback.UNIQUE_ID_PRESENT,
            AndroidKeyAttestation.checkDescription(kd(uniqueId = hex("01")), challenge),
        )
    }

    @Test
    fun descriptionChallengeMismatch() {
        assertEquals(
            AttestationFallback.CHALLENGE_MISMATCH,
            AndroidKeyAttestation.checkDescription(kd(ch = ByteArray(32) { 1 }), challenge),
        )
    }

    private companion object {
        const val LEAF =
            "3082017d30820123a003020102020836c6895557be5457300a06082a8648ce3d040303300f310d300b060355040313046c656166" +
                "3020170d3236313031313131343033395a180f32313236303931373131343033395a300f310d300b060355040313046c656166" +
                "3059301306072a8648ce3d020106082a8648ce3d030107034200040c66ffd8333ff4fef16b0717da82da896c47c608a6eb900f" +
                "1bdbe417405e68dbe2cea2575e1ca703655ef58e31a5cb4f992105d68de1153f05c6c6a897291a48a36730653044060a2b0601" +
                "0401d679020111043630340201640a01020201640a01020420000102030405060708090a0b0c0d0e0f101112131415161718191a" +
                "1b1c1d1e1f040030003000301d0603551d0e0416041491dd90915608df34583fa2dd00c82700b48410c1300a06082a8648ce3d04" +
                "03030348003045022100df58edbf963e2cf0440b5299d3a75f4a7d0ee54060a8d08e8d0f83efc921e8580220201d8a6b897180f6" +
                "77a7fce1a1681bee262588bccc60b640a72dbb4a1cc74f6a"
        const val LEAF_MALFORMED =
            "3082014b3081f2a0030201020208322bd4bc386811c4300a06082a8648ce3d040303300f310d300b060355040313046c656166" +
                "3020170d3236313031313131343033395a180f32313236303931373131343033395a300f310d300b060355040313046c656166" +
                "3059301306072a8648ce3d020106082a8648ce3d03010703420004e699f8dd4d90ab9e3644548bca3867e84fa4877d02794336" +
                "ab0038344d2fbe218d2e91d4326b4d1fa08efbb5b880aeeaf0493665f81dda7455c78398a39ece7ea33630343013060a2b0601" +
                "0401d67902011104053003020164301d0603551d0e0416041425800055af8327e240c10c44fce0a32152ffd63e300a06082a86" +
                "48ce3d0403030348003045022100c9a545a887aafb03ec0c21562d0e29c295b486c2e953ac7a0eb7837aa691dd1d022066bab2ae" +
                "b282fdac00c9d65db980231e8ccce04fe9f84b8c9761243cfe6c6c41"
        const val ROOT =
            "308201373081dda00302010202083bf0e87f1725a6a6300a06082a8648ce3d040303300f310d300b06035504031304726f6f74" +
                "3020170d3236313031313131343034305a180f32313236303931373131343034305a300f310d300b06035504031304726f6f74" +
                "3059301306072a8648ce3d020106082a8648ce3d030107034200045ec141c20adc23052b580aeefdcf40cbabfb94355114a2f5" +
                "cc50337621fbc275cffa2a42e8fdd1f3256c57fe792671974c8abf68499fd7843bbcafe1d42a1b29a321301f301d0603551d0e" +
                "0416041405894584e527b852201fadb66acff221306c48e1300a06082a8648ce3d0403030349003046022100f01c6a549c1273" +
                "9d24a06985f26340ed46aa1a58eec2c1045458b8389957c8b7022100ad098b052e61c82657a0fdabab882fac45bc2613b82b1aea" +
                "1658cc34a173ec73"
    }
}
