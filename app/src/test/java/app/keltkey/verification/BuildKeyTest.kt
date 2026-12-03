package app.keltkey.verification

import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The build line's key hash (post-build-signing M9, T8): the actual signer's hash with the stub, the compiled-in key
 * hash when the signer cannot be read, and no key with the policy, where the signer is never read.
 */
class BuildKeyTest {

    private val certificate = "a certificate".toByteArray()
    private val stub = PolicyAccess.Stub(StubReason.NOT_LISTED)
    private val policy = PolicyAccess.Policy(Developer("Jane", "jane@example.org"))

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    @Test
    fun keyHashIsTheFirstSevenHexCharactersOfTheSha256() {
        val expected = hex(MessageDigest.getInstance("SHA-256").digest(certificate)).take(7)
        assertEquals(expected, keyHash(certificate))
        assertEquals(7, keyHash(certificate).length)
    }

    @Test
    fun stubWithSignerShowsTheSignersHash() {
        assertEquals(keyHash(certificate), buildLineKey(stub, "2a56d07") { certificate })
        assertEquals(keyHash(certificate), buildLineKey(PolicyAccess.Stub(StubReason.NO_LIST), "") { certificate })
    }

    @Test
    fun stubWithoutSignerFallsBackToTheCompiledKeyHash() {
        assertEquals("2a56d07", buildLineKey(stub, "2a56d07") { null })
        assertNull(buildLineKey(PolicyAccess.Stub(StubReason.CHECK_FAILED), "") { null })
    }

    @Test
    fun policyShowsNoKeyAndNeverReadsTheSigner() {
        assertNull(buildLineKey(policy, "2a56d07") { throw AssertionError("signer read for the policy") })
    }
}
