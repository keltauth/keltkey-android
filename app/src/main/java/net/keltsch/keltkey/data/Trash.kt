package net.keltsch.keltkey.data

private const val HOUR_MILLIS = 60L * 60 * 1000
private const val DAY_MILLIS = 24 * HOUR_MILLIS

/** The fixed grace period (passkey-trash M2). */
const val TRASH_GRACE_MILLIS = 30 * DAY_MILLIS

/** How often the foreground loop purges and refreshes the countdown texts (T5). */
const val FOREGROUND_TICK_MILLIS = 60_000L

/** A ghost (passkey-trash M1). */
val CredentialEntity.inTrash: Boolean get() = deletedAt != null

/** Expired from exactly [TRASH_GRACE_MILLIS] after [deletedAt] on. The only rule a purge applies. */
fun isExpired(deletedAt: Long, now: Long): Boolean = now - deletedAt >= TRASH_GRACE_MILLIS

/** Time left until the purge, in the units the UI shows (M8). */
sealed interface Countdown {
    data class Days(val days: Int) : Countdown     // ≥ 1
    data class Hours(val hours: Int) : Countdown   // 1..23
    data object UnderAnHour : Countdown            // < 1 h, including an overdue ghost awaiting its purge
}

/** null = not in the trash (`Scheduled deletion: none`); otherwise the floor of the time left. */
fun scheduledDeletion(deletedAt: Long?, now: Long): Countdown? {
    if (deletedAt == null) return null
    val left = deletedAt + TRASH_GRACE_MILLIS - now
    return when {
        left >= DAY_MILLIS -> Countdown.Days((left / DAY_MILLIS).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        left >= HOUR_MILLIS -> Countdown.Hours((left / HOUR_MILLIS).toInt())
        else -> Countdown.UnderAnHour
    }
}
