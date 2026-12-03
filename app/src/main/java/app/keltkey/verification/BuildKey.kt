package app.keltkey.verification

import java.security.MessageDigest

/** ‹khash7› of a DER-encoded certificate: lowercase SHA-256, first 7 hex characters (fork-ready-builds T3). */
fun keyHash(certificate: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(certificate).joinToString("") { "%02x".format(it) }.take(7)

/**
 * The key hash the build line shows, or null for none (post-build-signing M9, T8): with the stub, the actual signer's
 * hash, or the compiled-in SIGNING_KEY_ID when [signer] returns null (none when that is empty); with the policy, none,
 * so the line is the origin alone. [signer] is called only for the stub.
 */
fun buildLineKey(access: PolicyAccess, compiledKeyId: String, signer: () -> ByteArray?): String? =
    when (access) {
        is PolicyAccess.Stub -> signer()?.let(::keyHash) ?: compiledKeyId.ifEmpty { null }
        is PolicyAccess.Policy -> null
    }
