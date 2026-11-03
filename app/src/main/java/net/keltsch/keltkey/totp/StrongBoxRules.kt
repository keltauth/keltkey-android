package net.keltsch.keltkey.totp

/**
 * When a TOTP import tries StrongBox, and the per-algorithm failure counter (totp-codes M9, §7.5;
 * setup-settings-info-tabs M18, T12). New codes of an algorithm try StrongBox while its switch is
 * on. The counter rises on every *Code rejected, retry* and is reset by *Code accepted* on a
 * StrongBox key and by every switch change; at [TURN_OFF_AT] KeltKey turns the switch off.
 */
object StrongBoxRules {
    const val TURN_OFF_AT = 3

    fun tryStrongBox(hasStrongBox: Boolean, useStrongBox: Boolean) = hasStrongBox && useStrongBox

    fun afterRetry(failures: Int) = failures + 1

    fun turnsOff(failures: Int) = failures >= TURN_OFF_AT

    fun afterStrongBoxAccepted() = 0
}
