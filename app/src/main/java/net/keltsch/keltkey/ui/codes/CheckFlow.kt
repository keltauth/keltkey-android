package net.keltsch.keltkey.ui.codes

import net.keltsch.keltkey.totp.StrongBoxRules

/** Which temporary key the check screen is showing codes of. */
enum class CheckKey { STRONGBOX, TEE }

/** A code shown on the check screen. */
class ShownCode(val code: String, val expiresAt: Long, val periodMillis: Long)

/** What the check screen offers in place of a code. */
enum class PromptButton { SHOW_CODE, SHOW_NEW_CODE }

/**
 * The check screen's state (totp-codes M8, T12, §7.6).
 *
 * @property codeShownForKey a code of [key] has been shown in this state; it enables the verdicts.
 * @property stopOffer the *Stop using StrongBox* dialog is due before the next automatic prompt.
 * @property autoPromptDone the automatic prompt of this key has started (a rotation that cancels it
 *   leaves this set, so the recreated screen offers *Show code* instead of prompting again).
 * @property lastShownAt when the last code was shown; stored as the entry's last use on save.
 */
data class CheckState(
    val key: CheckKey,
    val code: ShownCode?,
    val expired: Boolean,
    val codeShownForKey: Boolean,
    val stopOffer: Boolean,
    val autoPromptDone: Boolean,
    val lastShownAt: Long?,
)

/** What a verdict asks `AddCodeViewModel` to do. */
sealed interface CheckOutcome {
    /** Save with [keep]'s alias (deleting the other); [resetFailures] after a StrongBox success. */
    class Save(val keep: CheckKey, val resetFailures: Boolean, val lastShownAt: Long?) : CheckOutcome

    /** Delete both aliases, save nothing. */
    data object Discard : CheckOutcome
}

/** *Code rejected, retry*: the StrongBox alias goes, the counter becomes [failures], and [state] follows. */
class Retry(val state: CheckState, val failures: Int)

/**
 * The transitions of the check screen as pure functions (totp-codes §7.6). The view model performs
 * the side effects each result names (prompts, alias deletes, counter writes, saving, leaving).
 */
object CheckFlow {

    /** Entering: the StrongBox key if its import succeeded, else the TEE key; no code yet. */
    fun enter(strongBoxSucceeded: Boolean) = CheckState(
        key = if (strongBoxSucceeded) CheckKey.STRONGBOX else CheckKey.TEE,
        code = null,
        expired = false,
        codeShownForKey = false,
        stopOffer = false,
        autoPromptDone = false,
        lastShownAt = null,
    )

    /** One automatic prompt per key, and only after the stop dialog is answered. */
    fun startsAutoPrompt(s: CheckState) = !s.autoPromptDone && !s.stopOffer && s.code == null

    fun autoPromptStarted(s: CheckState) = s.copy(autoPromptDone = true)

    /** The prompt succeeded: show the code of the current key (the caller also clears the clipboard soon). */
    fun promptSucceeded(s: CheckState, code: ShownCode, shownAt: Long) =
        s.copy(code = code, expired = false, codeShownForKey = true, lastShownAt = shownAt)

    /** Cancelled or failed: no code, a *Show code* button. */
    fun promptFailed(s: CheckState) = s.copy(code = null, expired = false)

    /** The shown code expired: hide it and offer *Show new code*. */
    fun codeExpired(s: CheckState) = if (s.code == null) s else s.copy(code = null, expired = true)

    /** The button in place of the code, or `null` while a code shows. */
    fun promptButton(s: CheckState): PromptButton? = when {
        s.code != null -> null
        s.expired -> PromptButton.SHOW_NEW_CODE
        else -> PromptButton.SHOW_CODE
    }

    /** *Code accepted* and *Code rejected, retry* need a shown code of the current key; expiry keeps them. */
    fun verdictsEnabled(s: CheckState) = s.codeShownForKey

    /** *Code accepted*; `null` while disabled. */
    fun accepted(s: CheckState): CheckOutcome.Save? = if (!verdictsEnabled(s)) {
        null
    } else {
        CheckOutcome.Save(keep = s.key, resetFailures = s.key == CheckKey.STRONGBOX, lastShownAt = s.lastShownAt)
    }

    /** *Code rejected, retry* on a StrongBox key; `null` on the TEE key or while disabled. */
    fun rejectedRetry(s: CheckState, failures: Int): Retry? {
        if (s.key != CheckKey.STRONGBOX || !verdictsEnabled(s)) return null
        val next = StrongBoxRules.afterRetry(failures)
        val state = s.copy(
            key = CheckKey.TEE,
            code = null,
            expired = false,
            codeShownForKey = false,
            stopOffer = StrongBoxRules.offersStop(next),
            autoPromptDone = false,
        )
        return Retry(state, next)
    }

    /** *Code rejected, cancel* on the TEE key; always enabled there. */
    fun rejectedCancel(s: CheckState): CheckOutcome.Discard? = if (s.key == CheckKey.TEE) CheckOutcome.Discard else null

    /** Back, or the app going to the background (not a configuration change). */
    fun leave(): CheckOutcome.Discard = CheckOutcome.Discard

    /** The stop dialog was answered (stop or keep trying); the TEE code's automatic prompt follows. */
    fun stopOfferAnswered(s: CheckState) = s.copy(stopOffer = false)

    /** An import result started under generation [started] is stale once [current] moved on (§7.3). */
    fun isStale(started: Int, current: Int) = started != current
}
