package app.keltkey.ui.codes

import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * The three countdown tones (strongbox-self-test M18): the same sounds everywhere, always with the same
 * meaning. HIGH: 20 s or more left; MEDIUM: 10 s left; LOW (twice as long): the period has passed.
 */
enum class Tone(val hz: Int, val millis: Int) { HIGH(1200, 60), MEDIUM(900, 60), LOW(600, 150) }

/** A shown code's expiry and period, wall-clock milliseconds (strongbox-self-test §8.3). */
data class CodeTimer(val expiresAt: Long, val periodMillis: Long)

/** One tone due at wall-clock time [at]. */
data class ToneEvent(val at: Long, val tone: Tone)

/**
 * When the countdown tones play (strongbox-self-test M18, M20, M21, T12, §8.3). Pure: no Android, no
 * clock; every time is wall-clock milliseconds.
 */
object ToneSchedule {
    /** M20: a tone at every full 10 s before a shown code's expiry, and every 10 s on the list's 30 s grid. */
    const val MARK_MILLIS = 10_000L
    /** M21: no tone within this time after a focus move (TalkBack reads). */
    const val QUIET_MILLIS = 5_000L
    /** An event played later than this is dropped. */
    const val LATE_MILLIS = 1_000L
    /** A code that goes away this close to its expiry keeps its LOW. */
    const val EXPIRY_GRACE_MILLIS = 1_000L

    /** HIGH from 20 s left, MEDIUM from 10 s, else LOW. */
    fun toneFor(remainingMillis: Long): Tone = when {
        remainingMillis >= 2 * MARK_MILLIS -> Tone.HIGH
        remainingMillis >= MARK_MILLIS -> Tone.MEDIUM
        else -> Tone.LOW
    }

    /**
     * The earliest mark of [code] strictly after [after], or null once the code has expired. The marks
     * are `expiresAt − k · 10 000` for every `k ≥ 0` with `k · 10 000 < periodMillis`; the code's start
     * is no mark.
     */
    fun nextCodeEvent(code: CodeTimer, after: Long): ToneEvent? {
        if (code.expiresAt <= after) return null
        val k = min((code.periodMillis - 1) / MARK_MILLIS, (code.expiresAt - after - 1) / MARK_MILLIS)
        val remaining = k * MARK_MILLIS
        return ToneEvent(code.expiresAt - remaining, toneFor(remaining))
    }

    /** The list's grid: LOW at :00 and :30, HIGH at :10 and :40, MEDIUM at :20 and :50, strictly after [after]. */
    fun nextGridEvent(after: Long): ToneEvent {
        val g = (Math.floorDiv(after, MARK_MILLIS) + 1) * MARK_MILLIS
        val tone = when (Math.floorMod(g / MARK_MILLIS, 3L)) {
            0L -> Tone.LOW
            1L -> Tone.HIGH
            else -> Tone.MEDIUM
        }
        return ToneEvent(g, tone)
    }

    /**
     * A shown code's event while it has one; else the grid's when [grid]; else null. The grid resumes
     * strictly after the code's expiry, so the code's LOW is never repeated by the grid.
     */
    fun next(after: Long, code: CodeTimer?, grid: Boolean): ToneEvent? {
        code?.let { c -> nextCodeEvent(c, after)?.let { return it } }
        return if (grid) nextGridEvent(after) else null
    }

    /**
     * The code the tones follow: [current], or, when the code went away, [previous] while [now] is within
     * [EXPIRY_GRACE_MILLIS] before its expiry and less than [LATE_MILLIS] after it, so its LOW still plays.
     * A code closed earlier by the user loses its tones at once.
     */
    fun toneCode(current: CodeTimer?, previous: CodeTimer?, now: Long): CodeTimer? {
        if (current != null) return current
        if (previous == null) return null
        return previous.takeIf { now >= it.expiresAt - EXPIRY_GRACE_MILLIS && now < it.expiresAt + LATE_MILLIS }
    }

    /**
     * Whether [event] plays at [now]: not more than [LATE_MILLIS] late, and at least [QUIET_MILLIS] after
     * the last focus move. A skipped event is never played later (M21).
     */
    fun plays(event: ToneEvent, now: Long, lastFocusMoveAt: Long?): Boolean =
        now - event.at <= LATE_MILLIS &&
            (lastFocusMoveAt == null || event.at - lastFocusMoveAt >= QUIET_MILLIS)
}

/** The tones' PCM samples (strongbox-self-test §8.3). */
object TonePcm {
    private const val FADE_MILLIS = 5

    /** A sine at half scale, 16-bit mono, with a linear 5 ms fade in and out. */
    fun samples(tone: Tone, sampleRate: Int = 48_000): ShortArray {
        val n = sampleRate * tone.millis / 1000
        val fade = sampleRate * FADE_MILLIS / 1000
        return ShortArray(n) { i ->
            val envelope = minOf(1.0, i.toDouble() / fade, (n - 1 - i).toDouble() / fade)
            (0.5 * Short.MAX_VALUE * envelope * sin(2 * PI * tone.hz * i / sampleRate)).toInt().toShort()
        }
    }
}
