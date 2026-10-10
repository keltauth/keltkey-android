package net.keltsch.keltkey.webauthn

import java.io.ByteArrayOutputStream
import java.security.MessageDigest

class AttestedCredentialData(
    val aaguid: ByteArray,
    val credentialId: ByteArray,
    val cosePublicKey: ByteArray,
)

/**
 * WebAuthn authenticator data:
 * `rpIdHash[32] || flags[1] || signCount[4] || (aaguid[16] || credIdLen[2] || credId || coseKey)?`.
 * BE, BS and ED are never set.
 */
object AuthenticatorData {
    fun rpIdHash(rpId: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(rpId.toByteArray(Charsets.UTF_8))

    fun build(
        rpId: String,
        userPresent: Boolean,
        userVerified: Boolean,
        signCount: Long,
        attested: AttestedCredentialData?,
    ): ByteArray {
        require(signCount in 0..0xFFFFFFFFL) { "signCount out of uint32 range" }
        var flags = 0
        if (userPresent) flags = flags or AuthenticatorFlags.UP
        if (userVerified) flags = flags or AuthenticatorFlags.UV
        if (attested != null) flags = flags or AuthenticatorFlags.AT

        val out = ByteArrayOutputStream()
        out.write(rpIdHash(rpId))
        out.write(flags)
        for (i in 3 downTo 0) out.write(((signCount ushr (8 * i)) and 0xFF).toInt())
        if (attested != null) {
            require(attested.aaguid.size == 16) { "AAGUID must be 16 bytes" }
            require(attested.credentialId.size in 16..1023) { "credentialId must be 16..1023 bytes" }
            out.write(attested.aaguid)
            out.write((attested.credentialId.size ushr 8) and 0xFF)
            out.write(attested.credentialId.size and 0xFF)
            out.write(attested.credentialId)
            out.write(attested.cosePublicKey)
        }
        return out.toByteArray()
    }
}
