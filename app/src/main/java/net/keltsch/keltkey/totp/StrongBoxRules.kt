package net.keltsch.keltkey.totp

/**
 * When a TOTP import tries StrongBox, and the per-algorithm failure counter (totp-codes M9, T6,
 * §7.5). The counter rises on every *Code rejected, retry* and is reset only by *Code accepted* on
 * a StrongBox key; at [STOP_OFFER_AT] the check screen offers to stop using StrongBox.
 */
object StrongBoxRules {
    const val STOP_OFFER_AT = 3

    fun tryStrongBox(hasStrongBox: Boolean, stopped: Boolean) = hasStrongBox && !stopped

    fun afterRetry(failures: Int) = failures + 1

    fun offersStop(failures: Int) = failures >= STOP_OFFER_AT

    fun afterStrongBoxAccepted() = 0
}
