package net.keltsch.keltkey.webauthn

import java.security.cert.CertificateEncodingException
import java.security.cert.X509Certificate
import java.security.interfaces.ECPublicKey

/** Why android-key was not produced. Logged by name only; never carries certificate data. */
enum class AttestationFallback {
    GENERATION_FAILED, CHAIN_UNAVAILABLE, CHAIN_TOO_SHORT, CERT_ENCODING_FAILED, PUBLIC_KEY_MISMATCH,
    KEY_DESCRIPTION_MISSING, KEY_DESCRIPTION_INVALID, CHALLENGE_MISMATCH, SOFTWARE_ATTESTATION,
    UNIQUE_ID_PRESENT, CHECK_ERROR,
}

/** The first six fields of the Keystore key description (OID 1.3.6.1.4.1.11129.2.1.17). */
class KeyDescription(
    val attestationVersion: Long,
    val attestationSecurityLevel: Int,
    val keyMintVersion: Long,
    val keyMintSecurityLevel: Int,
    val attestationChallenge: ByteArray,
    val uniqueId: ByteArray,
) {
    companion object {
        const val OID = "1.3.6.1.4.1.11129.2.1.17"

        private const val TAG_SEQUENCE = 0x30
        private const val TAG_INTEGER = 0x02
        private const val TAG_ENUMERATED = 0x0A
        private const val TAG_OCTET_STRING = 0x04
        private const val MAX_CHALLENGE = 128

        /** [extensionValue] is X509Certificate.getExtensionValue(OID): an OCTET STRING wrapping the DER. */
        fun parseExtension(extensionValue: ByteArray): KeyDescription? {
            val r = DerReader(extensionValue, 0, extensionValue.size)
            val inner = r.read(TAG_OCTET_STRING) ?: return null
            if (!r.atEnd()) return null
            return parse(extensionValue.copyOfRange(inner.start, inner.end))
        }

        /** Parses the DER KeyDescription SEQUENCE; null = malformed. Elements after uniqueId are skipped. */
        fun parse(der: ByteArray): KeyDescription? {
            val outer = DerReader(der, 0, der.size)
            val seq = outer.read(TAG_SEQUENCE) ?: return null
            if (!outer.atEnd()) return null
            val r = DerReader(der, seq.start, seq.end)
            val version = r.read(TAG_INTEGER)?.let { unsignedInteger(der, it) } ?: return null
            val attLevel = r.read(TAG_ENUMERATED)?.let { enumerated(der, it) } ?: return null
            val kmVersion = r.read(TAG_INTEGER)?.let { unsignedInteger(der, it) } ?: return null
            val kmLevel = r.read(TAG_ENUMERATED)?.let { enumerated(der, it) } ?: return null
            val challenge = r.read(TAG_OCTET_STRING) ?: return null
            if (challenge.length > MAX_CHALLENGE) return null
            val uniqueId = r.read(TAG_OCTET_STRING) ?: return null
            return KeyDescription(
                version, attLevel, kmVersion, kmLevel,
                der.copyOfRange(challenge.start, challenge.end), der.copyOfRange(uniqueId.start, uniqueId.end),
            )
        }
    }
}

/** 1–8 content bytes, unsigned big-endian (a leading 00 is allowed). */
private fun unsignedInteger(der: ByteArray, c: DerReader.Content): Long? {
    if (c.length !in 1..8) return null
    var v = 0L
    for (i in c.start until c.end) v = (v shl 8) or (der[i].toLong() and 0xFF)
    return v
}

/** Exactly one content byte. */
private fun enumerated(der: ByteArray, c: DerReader.Content): Int? =
    if (c.length == 1) der[c.start].toInt() and 0xFF else null

/** Minimal DER reader over buf[pos, end): definite lengths with at most 3 length bytes. */
private class DerReader(private val buf: ByteArray, private var pos: Int, private val end: Int) {
    class Content(val start: Int, val end: Int) {
        val length get() = end - start
    }

    fun atEnd() = pos == end

    /** Reads one element with [tag]; null on a different tag, a bad length or truncation. */
    fun read(tag: Int): Content? {
        if (pos >= end || (buf[pos].toInt() and 0xFF) != tag) return null
        var p = pos + 1
        if (p >= end) return null
        val first = buf[p++].toInt() and 0xFF
        val length: Int
        if (first < 0x80) {
            length = first
        } else {
            val n = first and 0x7F
            if (n == 0 || n > 3 || p + n > end) return null
            var l = 0
            repeat(n) { l = (l shl 8) or (buf[p++].toInt() and 0xFF) }
            length = l
        }
        if (length > end - p) return null
        pos = p + length
        return Content(p, p + length)
    }
}

sealed interface AndroidKeyCheck {
    class Ok(val x5c: List<ByteArray>) : AndroidKeyCheck
    class Failed(val reason: AttestationFallback) : AndroidKeyCheck
}

/** In-app check of a Keystore attestation chain before it is returned as android-key (design §6). */
object AndroidKeyAttestation {
    private const val SECURITY_LEVEL_TRUSTED_ENVIRONMENT = 1
    private const val SECURITY_LEVEL_STRONGBOX = 2

    /** Never throws; the first failing step decides the reason. */
    fun check(chain: List<X509Certificate>, cosePublicKey: ByteArray, clientDataHash: ByteArray): AndroidKeyCheck =
        try {
            checkChain(chain, cosePublicKey, clientDataHash)
        } catch (e: CertificateEncodingException) {
            AndroidKeyCheck.Failed(AttestationFallback.CERT_ENCODING_FAILED)
        } catch (e: Exception) {
            AndroidKeyCheck.Failed(AttestationFallback.CHECK_ERROR)
        }

    private fun checkChain(
        chain: List<X509Certificate>,
        cosePublicKey: ByteArray,
        clientDataHash: ByteArray,
    ): AndroidKeyCheck {
        if (chain.size < 2) return failed(AttestationFallback.CHAIN_TOO_SHORT)
        val leaf = chain[0]
        val leafKey = leaf.publicKey as? ECPublicKey ?: return failed(AttestationFallback.PUBLIC_KEY_MISMATCH)
        val leafCose = try {
            CoseKey.ec2P256(leafKey)
        } catch (e: IllegalArgumentException) {
            return failed(AttestationFallback.PUBLIC_KEY_MISMATCH)
        }
        if (!leafCose.contentEquals(cosePublicKey)) return failed(AttestationFallback.PUBLIC_KEY_MISMATCH)
        val ext = leaf.getExtensionValue(KeyDescription.OID) ?: return failed(AttestationFallback.KEY_DESCRIPTION_MISSING)
        val kd = KeyDescription.parseExtension(ext) ?: return failed(AttestationFallback.KEY_DESCRIPTION_INVALID)
        checkDescription(kd, clientDataHash)?.let { return failed(it) }
        return AndroidKeyCheck.Ok(chain.map { it.encoded })
    }

    /** Steps 5–7 of design §6.2: challenge, hardware security levels, empty uniqueId. null = ok. */
    internal fun checkDescription(kd: KeyDescription, clientDataHash: ByteArray): AttestationFallback? {
        val hardware = setOf(SECURITY_LEVEL_TRUSTED_ENVIRONMENT, SECURITY_LEVEL_STRONGBOX)
        return when {
            !kd.attestationChallenge.contentEquals(clientDataHash) -> AttestationFallback.CHALLENGE_MISMATCH
            kd.attestationSecurityLevel !in hardware || kd.keyMintSecurityLevel !in hardware ->
                AttestationFallback.SOFTWARE_ATTESTATION
            kd.uniqueId.isNotEmpty() -> AttestationFallback.UNIQUE_ID_PRESENT
            else -> null
        }
    }

    private fun failed(reason: AttestationFallback) = AndroidKeyCheck.Failed(reason)
}
