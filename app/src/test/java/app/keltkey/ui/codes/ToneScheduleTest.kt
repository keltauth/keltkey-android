package app.keltkey.ui.codes

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The countdown tones' schedule and samples (strongbox-self-test T12, M18–M21, §8.3, §12). */
class ToneScheduleTest {

    /** Every event of [code] from [from] on, as (seconds left, tone). */
    private fun events(code: CodeTimer, from: Long): List<Pair<Long, Tone>> {
        val out = mutableListOf<Pair<Long, Tone>>()
        var after = from
        while (true) {
            val e = ToneSchedule.nextCodeEvent(code, after) ?: break
            out += (code.expiresAt - e.at) / 1000 to e.tone
            after = e.at
        }
        return out
    }

    private fun fromStart(periodSeconds: Long): List<Pair<Long, Tone>> {
        val code = CodeTimer(expiresAt = 1_000_000, periodMillis = periodSeconds * 1000)
        return events(code, code.expiresAt - code.periodMillis)
    }

    @Test
    fun toneForTheTimeLeft() {
        assertEquals(Tone.LOW, ToneSchedule.toneFor(0))
        assertEquals(Tone.MEDIUM, ToneSchedule.toneFor(10_000))
        assertEquals(Tone.MEDIUM, ToneSchedule.toneFor(19_999))
        assertEquals(Tone.HIGH, ToneSchedule.toneFor(20_000))
        assertEquals(Tone.HIGH, ToneSchedule.toneFor(50_000))
    }

    @Test
    fun sixtySecondCodeFromTheStart() {
        assertEquals(
            listOf(50L to Tone.HIGH, 40L to Tone.HIGH, 30L to Tone.HIGH, 20L to Tone.HIGH, 10L to Tone.MEDIUM, 0L to Tone.LOW),
            fromStart(60),
        )
    }

    @Test
    fun fortyFiveSecondCodeFromTheStart() {
        assertEquals(
            listOf(40L to Tone.HIGH, 30L to Tone.HIGH, 20L to Tone.HIGH, 10L to Tone.MEDIUM, 0L to Tone.LOW),
            fromStart(45),
        )
    }

    @Test
    fun thirtySecondCodeFromTheStart() {
        assertEquals(listOf(20L to Tone.HIGH, 10L to Tone.MEDIUM, 0L to Tone.LOW), fromStart(30))
    }

    @Test
    fun fifteenSecondCodeFromTheStart() {
        assertEquals(listOf(10L to Tone.MEDIUM, 0L to Tone.LOW), fromStart(15))
    }

    @Test
    fun tenSecondCodeFromTheStart() {
        assertEquals(listOf(0L to Tone.LOW), fromStart(10))
    }

    @Test
    fun fromTheMiddleOfThePeriod() {
        val code = CodeTimer(expiresAt = 1_000_000, periodMillis = 60_000)
        // 35 s left: the next mark is at 30 s left.
        assertEquals(ToneEvent(970_000, Tone.HIGH), ToneSchedule.nextCodeEvent(code, 965_000))
        // 15 s left: MEDIUM at 10 s, then LOW.
        assertEquals(listOf(10L to Tone.MEDIUM, 0L to Tone.LOW), events(code, 985_000))
        val short = CodeTimer(expiresAt = 1_000_000, periodMillis = 30_000)
        assertEquals(ToneEvent(990_000, Tone.MEDIUM), ToneSchedule.nextCodeEvent(short, 985_500))
    }

    @Test
    fun atAMarkExactlyTheNextMarkIsStrictlyAfter() {
        val code = CodeTimer(expiresAt = 1_000_000, periodMillis = 30_000)
        assertEquals(ToneEvent(990_000, Tone.MEDIUM), ToneSchedule.nextCodeEvent(code, 980_000))
        assertEquals(ToneEvent(1_000_000, Tone.LOW), ToneSchedule.nextCodeEvent(code, 990_000))
    }

    @Test
    fun noEventAtOrAfterTheExpiry() {
        val code = CodeTimer(expiresAt = 1_000_000, periodMillis = 30_000)
        assertNull(ToneSchedule.nextCodeEvent(code, 1_000_000))
        assertNull(ToneSchedule.nextCodeEvent(code, 1_005_000))
    }

    @Test
    fun gridAtAndBetweenItsMarks() {
        val minute = 60_000L * 1_000_000   // a full minute of epoch time
        val expected = listOf(Tone.HIGH, Tone.MEDIUM, Tone.LOW, Tone.HIGH, Tone.MEDIUM, Tone.LOW)
        // At :00, :10, :20, :30, :40, :50 the next is the following mark (strictly after).
        for (s in 0 until 6) {
            val at = minute + s * 10_000L
            assertEquals("at :${s}0", ToneEvent(at + 10_000, expected[s]), ToneSchedule.nextGridEvent(at))
            assertEquals("after :${s}0", ToneEvent(at + 10_000, expected[s]), ToneSchedule.nextGridEvent(at + 4_321))
            assertEquals("before :${s + 1}0", ToneEvent(at + 10_000, expected[s]), ToneSchedule.nextGridEvent(at + 9_999))
        }
        // :00 and :30 are LOW, :10 and :40 HIGH, :20 and :50 MEDIUM.
        assertEquals(ToneEvent(minute, Tone.LOW), ToneSchedule.nextGridEvent(minute - 1))
        assertEquals(ToneEvent(minute + 30_000, Tone.LOW), ToneSchedule.nextGridEvent(minute + 29_999))
    }

    @Test
    fun nextUsesOnlyTheCodeWhileItHasEventsThenResumesTheGrid() {
        val minute = 60_000L * 1_000_000
        val code = CodeTimer(expiresAt = minute + 30_000, periodMillis = 30_000)
        val out = mutableListOf<ToneEvent>()
        var after = minute + 5_000
        repeat(5) {
            val e = ToneSchedule.next(after, code, grid = true)!!
            out += e
            after = e.at
        }
        assertEquals(
            listOf(
                ToneEvent(minute + 10_000, Tone.HIGH),
                ToneEvent(minute + 20_000, Tone.MEDIUM),
                ToneEvent(minute + 30_000, Tone.LOW),   // the code's LOW, once
                ToneEvent(minute + 40_000, Tone.HIGH),  // the grid, strictly after the expiry
                ToneEvent(minute + 50_000, Tone.MEDIUM),
            ),
            out,
        )
    }

    @Test
    fun nextWithoutGridEndsWithTheCode() {
        val code = CodeTimer(expiresAt = 1_000_000, periodMillis = 30_000)
        assertEquals(ToneEvent(1_000_000, Tone.LOW), ToneSchedule.next(995_000, code, grid = false))
        assertNull(ToneSchedule.next(1_000_000, code, grid = false))
        assertNull(ToneSchedule.next(1_000_000, null, grid = false))
        assertEquals(ToneSchedule.nextGridEvent(1_000_000), ToneSchedule.next(1_000_000, null, grid = true))
    }

    @Test
    fun toneCodeKeepsACodeThatWentAwayWithinTheGrace() {
        val previous = CodeTimer(expiresAt = 1_000_000, periodMillis = 30_000)
        val current = CodeTimer(expiresAt = 1_030_000, periodMillis = 30_000)
        assertSame(current, ToneSchedule.toneCode(current, previous, 999_500))
        assertSame(previous, ToneSchedule.toneCode(null, previous, 999_000))
        assertSame(previous, ToneSchedule.toneCode(null, previous, 999_500))
        assertSame(previous, ToneSchedule.toneCode(null, previous, 1_000_999))
        assertNull(ToneSchedule.toneCode(null, previous, 1_001_000))
        assertNull(ToneSchedule.toneCode(null, null, 999_500))
    }

    @Test
    fun toneCodeDropsACodeClosedEarlier() {
        val previous = CodeTimer(expiresAt = 1_000_000, periodMillis = 30_000)
        assertNull(ToneSchedule.toneCode(null, previous, 998_999))
        assertNull(ToneSchedule.toneCode(null, previous, 985_000))
    }

    @Test
    fun playsOnlyFiveSecondsAfterAFocusMove() {
        val e = ToneEvent(100_000, Tone.HIGH)
        assertFalse(ToneSchedule.plays(e, now = 100_000, lastFocusMoveAt = 95_001))   // 4 999 ms
        assertTrue(ToneSchedule.plays(e, now = 100_000, lastFocusMoveAt = 95_000))    // 5 000 ms
        assertTrue(ToneSchedule.plays(e, now = 100_000, lastFocusMoveAt = null))
        assertFalse(ToneSchedule.plays(e, now = 100_600, lastFocusMoveAt = 100_500))  // a move after the event time
    }

    @Test
    fun aLateEventIsDropped() {
        val e = ToneEvent(100_000, Tone.LOW)
        assertTrue(ToneSchedule.plays(e, now = 101_000, lastFocusMoveAt = null))
        assertFalse(ToneSchedule.plays(e, now = 101_001, lastFocusMoveAt = null))
    }

    @Test
    fun samplesHaveTheLengthOfTheTone() {
        assertEquals(2_880, TonePcm.samples(Tone.HIGH).size)
        assertEquals(2_880, TonePcm.samples(Tone.MEDIUM).size)
        assertEquals(7_200, TonePcm.samples(Tone.LOW).size)
    }

    @Test
    fun samplesFadeInAndOutAndStayAtHalfScale() {
        for (tone in Tone.entries) {
            val s = TonePcm.samples(tone)
            assertTrue("$tone first", abs(s.first().toInt()) < 100)
            assertTrue("$tone last", abs(s.last().toInt()) < 100)
            assertTrue("$tone peak", s.maxOf { abs(it.toInt()) } <= Short.MAX_VALUE / 2)
        }
    }

    @Test
    fun samplesHaveTheTonesFrequency() {
        for (tone in Tone.entries) {
            val s = TonePcm.samples(tone)
            var crossings = 0
            var sign = 0
            for (v in s) {
                val now = v.toInt().coerceIn(-1, 1)
                if (now != 0) {
                    if (sign != 0 && now != sign) crossings++
                    sign = now
                }
            }
            val expected = 2 * tone.hz * tone.millis / 1000
            assertTrue("$tone: $crossings crossings, about $expected", abs(crossings - expected) <= 2)
        }
    }
}
