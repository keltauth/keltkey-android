package app.keltkey.totp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * The pure half of a code (totp-codes §8.3). The HMAC is computed here with `javax.crypto.Mac`,
 * standing in for the hardware `Mac`, and handed to [truncate], as `CodesViewModel.codeShown` does.
 */
class TotpCodeTest {

    private val sha1Seed = "12345678901234567890".toByteArray()
    private val sha256Seed = "12345678901234567890123456789012".toByteArray()
    private val sha512Seed = "1234567890123456789012345678901234567890123456789012345678901234".toByteArray()

    private fun code(alg: TotpAlgorithm, seed: ByteArray, seconds: Long, digits: Int = 8, period: Int = 30): String {
        val mac = Mac.getInstance(alg.jcaName).apply { init(SecretKeySpec(seed, alg.jcaName)) }
        return truncate(mac.doFinal(counterBytes(timeStep(seconds * 1000, period))), digits)
    }

    private val times = listOf(59L, 1111111109L, 1111111111L, 1234567890L, 2000000000L, 20000000000L)

    @Test
    fun rfc6238AppendixBSha1() {
        val expected = listOf("94287082", "07081804", "14050471", "89005924", "69279037", "65353130")
        assertEquals(expected, times.map { code(TotpAlgorithm.SHA1, sha1Seed, it) })
    }

    @Test
    fun rfc6238AppendixBSha256() {
        val expected = listOf("46119246", "68084774", "67062674", "91819424", "90698825", "77737706")
        assertEquals(expected, times.map { code(TotpAlgorithm.SHA256, sha256Seed, it) })
    }

    @Test
    fun rfc6238AppendixBSha512() {
        val expected = listOf("90693936", "25091201", "99943326", "93441116", "38618901", "47863826")
        assertEquals(expected, times.map { code(TotpAlgorithm.SHA512, sha512Seed, it) })
    }

    @Test
    fun sixDigitCodesAreZeroPadded() {
        // 07081804 at 8 digits is 081804 at 6.
        assertEquals("081804", code(TotpAlgorithm.SHA1, sha1Seed, 1111111109L, digits = 6))
    }

    @Test
    fun truncateFollowsRfc4226Section54() {
        val hmac = hex("1f8698690e02ca16618550ef7f19da8e945b555a")
        assertEquals("872921", truncate(hmac, 6))
        assertEquals("7872921", truncate(hmac, 7))
        assertEquals("57872921", truncate(hmac, 8))
    }

    @Test
    fun counterBytesAreEightBytesBigEndian() {
        assertArrayEquals(ByteArray(8), counterBytes(0))
        assertArrayEquals(hex("0000000000000001"), counterBytes(1))
        assertArrayEquals(hex("00000000023523ec"), counterBytes(37037036))
        assertArrayEquals(hex("0102030405060708"), counterBytes(0x0102030405060708))
    }

    @Test
    fun timeStepChangesExactlyAtPeriodBoundaries() {
        assertEquals(0L, timeStep(0, 30))
        assertEquals(0L, timeStep(29_999, 30))
        assertEquals(1L, timeStep(30_000, 30))
        assertEquals(1L, timeStep(59_999, 30))
        assertEquals(2L, timeStep(60_000, 30))
        assertEquals(5L, timeStep(59_999, 10))
        assertEquals(1L, timeStep(300_000, 300))
    }

    @Test
    fun expiresAtIsTheEndOfTheStep() {
        assertEquals(30_000L, expiresAt(0, 30))
        assertEquals(60_000L, expiresAt(1, 30))
        assertEquals(37_037_037L * 30_000, expiresAt(37_037_036, 30))
        assertEquals(600_000L, expiresAt(1, 300))
    }

    @Test
    fun clearAtIsOnePeriodAfterExpiry() {
        assertEquals(90_000L, clearAt(60_000, 30))
        assertEquals(70_000L, clearAt(60_000, 10))
        assertEquals(900_000L, clearAt(600_000, 300))
    }

    @Test
    fun secondsLeftRoundsUpAndStopsAtZero() {
        assertEquals(0, secondsLeft(expiresAt = 60_000, nowMillis = 60_000))
        assertEquals(1, secondsLeft(expiresAt = 60_000, nowMillis = 59_999))
        assertEquals(1, secondsLeft(expiresAt = 60_000, nowMillis = 59_001))
        assertEquals(1, secondsLeft(expiresAt = 60_000, nowMillis = 59_000))
        assertEquals(2, secondsLeft(expiresAt = 60_000, nowMillis = 58_999))
        assertEquals(30, secondsLeft(expiresAt = 60_000, nowMillis = 30_000))
        assertEquals(0, secondsLeft(expiresAt = 60_000, nowMillis = 61_000))
    }

    @Test
    fun groupedSplitsTheCodeInHalves() {
        assertEquals("123 456", grouped("123456"))
        assertEquals("123 4567", grouped("1234567"))
        assertEquals("1234 5678", grouped("12345678"))
        assertEquals("000 001", grouped("000001"))
    }

    private fun hex(s: String) = ByteArray(s.length / 2) { s.substring(2 * it, 2 * it + 2).toInt(16).toByte() }
}
