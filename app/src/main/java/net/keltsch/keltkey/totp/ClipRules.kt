package net.keltsch.keltkey.totp

/** KeltKey's last copy: the marker it put on the clip and when the clip is to be cleared (totp-codes §9). */
data class Pending(val marker: String, val clearAt: Long)

/** What `CodeClipboard.tryClear` does now. */
sealed interface ClipDecision {
    /** Not yet: before the clear time, or without window focus (reading the clip needs focus). */
    data object Wait : ClipDecision

    /** Clear the clip if it still carries the pending marker; drop the pending entry either way. */
    data object ClearIfOurs : ClipDecision

    /** Nothing is pending. */
    data object Forget : ClipDecision
}

/**
 * The clipboard clearing rule (totp-codes M17, T17). A pending clear waits for focus however late
 * it returns: it is never dropped for being overdue.
 */
object ClipRules {
    fun decide(p: Pending?, now: Long, focused: Boolean): ClipDecision = when {
        p == null -> ClipDecision.Forget
        !focused || now < p.clearAt -> ClipDecision.Wait
        else -> ClipDecision.ClearIfOurs
    }
}
