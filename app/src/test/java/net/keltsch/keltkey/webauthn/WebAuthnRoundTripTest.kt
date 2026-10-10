package net.keltsch.keltkey.webauthn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec

/** Create → sign → verify with a key reconstructed from the COSE bytes inside authData. */
class WebAuthnRoundTripTest {
    @Test
    fun signatureVerifiesWithKeyFromCose() {
        val kp = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val credId = ByteArray(32) { (it * 7).toByte() }
        val authData = AuthenticatorData.build(
            "example.com", true, true, 0,
            AttestedCredentialData(WebAuthn.AAGUID_BYTES, credId, CoseKey.ec2P256(kp.public as ECPublicKey)),
        )
        val attObj = AttestationObject.build(authData, AttestationStatement.None)
        assertEquals(0xA3, attObj[0].toInt() and 0xFF)

        val clientDataHash = ClientDataJson.hash(
            ClientDataJson.build(ClientDataJson.TYPE_CREATE, byteArrayOf(9, 9), "https://example.com", null),
        )
        val sig = Signature.getInstance("SHA256withECDSA").run {
            initSign(kp.private); update(authData); update(clientDataHash); sign()
        }
        assertEquals(0x30, sig[0].toInt() and 0xFF) // ASN.1 DER SEQUENCE

        // COSE key starts after rpIdHash(32) + flags(1) + count(4) + aaguid(16) + len(2) + credId(32)
        val cose = authData.copyOfRange(87, authData.size)
        val x = BigInteger(1, cose.copyOfRange(10, 42))
        val y = BigInteger(1, cose.copyOfRange(45, 77))
        val params = AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }
            .getParameterSpec(ECParameterSpec::class.java)
        val rebuilt = KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(ECPoint(x, y), params))

        val ok = Signature.getInstance("SHA256withECDSA").run {
            initVerify(rebuilt); update(authData); update(clientDataHash); verify(sig)
        }
        assertTrue(ok)
    }
}
