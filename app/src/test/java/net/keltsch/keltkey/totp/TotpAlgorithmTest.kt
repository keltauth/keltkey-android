package net.keltsch.keltkey.totp

import net.keltsch.keltkey.R
import org.junit.Assert.assertEquals
import org.junit.Test

/** Labels, JCA names and Keystore digests of the three algorithms (totp-codes §5.1, G2). */
class TotpAlgorithmTest {

    @Test
    fun eachLabelIsTheMatchingNonTranslatableResource() {
        assertEquals(R.string.algorithm_sha1, TotpAlgorithm.SHA1.labelRes)
        assertEquals(R.string.algorithm_sha256, TotpAlgorithm.SHA256.labelRes)
        assertEquals(R.string.algorithm_sha512, TotpAlgorithm.SHA512.labelRes)
    }

    @Test
    fun jcaNamesAreTheHmacAlgorithms() {
        assertEquals("HmacSHA1", TotpAlgorithm.SHA1.jcaName)
        assertEquals("HmacSHA256", TotpAlgorithm.SHA256.jcaName)
        assertEquals("HmacSHA512", TotpAlgorithm.SHA512.jcaName)
    }

    @Test
    fun digestsAreTheKeyPropertiesValues() {
        // KeyProperties.DIGEST_SHA1, DIGEST_SHA256, DIGEST_SHA512.
        assertEquals("SHA-1", TotpAlgorithm.SHA1.digest)
        assertEquals("SHA-256", TotpAlgorithm.SHA256.digest)
        assertEquals("SHA-512", TotpAlgorithm.SHA512.digest)
    }

    @Test
    fun thereAreExactlyThreeAlgorithmsInRfcOrder() {
        assertEquals(listOf("SHA1", "SHA256", "SHA512"), TotpAlgorithm.entries.map { it.name })
    }
}
