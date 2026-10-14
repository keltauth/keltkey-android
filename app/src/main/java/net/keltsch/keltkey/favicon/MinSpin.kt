package net.keltsch.keltkey.favicon

/** The minimum time a manual refresh's spinner must be visible (favicon-manual-refresh M6, T6). */
const val MIN_SPIN_MS = 450L

/**
 * How much longer the spinner must stay after an attempt that took [elapsedMillis]. Clamped at both
 * ends: an elapsed time beyond the minimum gives 0, and a clock that jumped backwards yields at most
 * [MIN_SPIN_MS] — never more, and never a negative delay. A backwards clock must not *shorten* the
 * spin, which is why the lower end is the full minimum rather than 0.
 */
fun minSpinRemaining(elapsedMillis: Long): Long = (MIN_SPIN_MS - elapsedMillis).coerceIn(0L, MIN_SPIN_MS)
