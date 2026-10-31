package net.keltsch.keltkey.totp

import javax.crypto.SecretKey

/**
 * A TOTP secret on its way into the hardware (totp-codes M4, T4). [getEncoded] returns the array
 * itself, not a copy, so that [destroy] after the imports zeroes the very bytes the Keystore SPI
 * read. Never wrap it in a `SecretKeySpec` (which copies), and use it only inside [use].
 */
class TotpSecret(private val bytes: ByteArray, private val algorithm: TotpAlgorithm) : SecretKey {
    override fun getAlgorithm() = algorithm.jcaName          // "HmacSHA1", "HmacSHA256", "HmacSHA512"
    override fun getFormat() = "RAW"
    override fun getEncoded(): ByteArray = bytes             // the array itself, on purpose
    override fun destroy() = bytes.fill(0)
    override fun isDestroyed() = bytes.all { it == 0.toByte() }
}

/** Runs [block] and zeroes the secret on every exit. */
inline fun <R> TotpSecret.use(block: (TotpSecret) -> R): R = try { block(this) } finally { destroy() }
