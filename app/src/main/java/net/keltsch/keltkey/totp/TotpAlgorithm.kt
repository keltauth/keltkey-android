package net.keltsch.keltkey.totp

import androidx.annotation.StringRes
import net.keltsch.keltkey.R

/**
 * The hash algorithms of a TOTP entry (totp-codes M1, §5.1). Stored by name.
 *
 * [digest] is the Keystore digest of the HMAC key. The literals are the values of
 * `KeyProperties.DIGEST_SHA1`, `DIGEST_SHA256` and `DIGEST_SHA512`, written out so that this file
 * needs no `android.*` import and stays JVM-testable. [labelRes] is the only source of an
 * algorithm's label in the UI; log lines use the enum name.
 */
enum class TotpAlgorithm(val jcaName: String, val digest: String, @param:StringRes val labelRes: Int) {
    SHA1("HmacSHA1", "SHA-1", R.string.algorithm_sha1),
    SHA256("HmacSHA256", "SHA-256", R.string.algorithm_sha256),
    SHA512("HmacSHA512", "SHA-512", R.string.algorithm_sha512),
}
