package net.keltsch.keltkey.favicon

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

/** The capped, deadline-checked body read (favicon-display-name D10, D12, T16, design §6.3). */
class ReadAtMostTest {

    private val never = Long.MAX_VALUE
    private val zeroClock = { 0L }

    private fun bytes(n: Int) = ByteArray(n) { (it % 251).toByte() }

    @Test
    fun exactlyTheLimitIsReturnedWithoutTruncation() {
        val r = readAtMost(ByteArrayInputStream(bytes(32 * 1024)), 32 * 1024, truncate = false, never, zeroClock)
        assertArrayEquals(bytes(32 * 1024), (r as ReadResult.Bytes).bytes)
    }

    @Test
    fun oneByteOverTheLimitWithoutTruncationIsTooLarge() {
        val r = readAtMost(ByteArrayInputStream(bytes(32 * 1024 + 1)), 32 * 1024, truncate = false, never, zeroClock)
        assertSame(ReadResult.TooLarge, r)
    }

    @Test
    fun withTruncationNothingIsReadPastTheLimit() {
        val input = ByteArrayInputStream(bytes(64 * 1024 + 1))
        val r = readAtMost(input, 64 * 1024, truncate = true, never, zeroClock)
        assertArrayEquals(bytes(64 * 1024), (r as ReadResult.Bytes).bytes)
        assertEquals(1, input.available())
    }

    @Test
    fun anEmptyStreamGivesEmptyBytes() {
        val r = readAtMost(ByteArrayInputStream(ByteArray(0)), 1024, truncate = false, never, zeroClock)
        assertEquals(0, (r as ReadResult.Bytes).bytes.size)
    }

    @Test
    fun aSlowStreamStopsAtTheDeadline() {
        var now = 0L
        val reads = intArrayOf(0)
        val slow = object : InputStream() {
            override fun read(): Int = 1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                reads[0]++
                now += 100 // every byte takes 100 ms
                b[off] = 1
                return 1
            }
        }
        val r = readAtMost(slow, 32 * 1024, truncate = false, deadlineMillis = 1_000, clock = { now })
        assertSame(ReadResult.TimeBudget, r)
        assertEquals(10, reads[0])
    }

    @Test
    fun aZeroByteReadAlsoChecksTheDeadline() {
        var now = 0L
        val stalled = object : InputStream() {
            override fun read(): Int = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                now += 600
                return 0
            }
        }
        assertSame(ReadResult.TimeBudget, readAtMost(stalled, 1024, truncate = true, deadlineMillis = 1_000, clock = { now }))
    }

    @Test
    fun aPassedDeadlineGivesTimeBudgetAfterTheFirstChunk() {
        val input = ByteArrayInputStream(bytes(20_000))
        val r = readAtMost(input, 32 * 1024, truncate = false, deadlineMillis = 5, clock = { 10L })
        assertSame(ReadResult.TimeBudget, r)
        assertTrue(input.available() > 0)
    }
}
