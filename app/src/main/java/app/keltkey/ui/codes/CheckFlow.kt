package app.keltkey.ui.codes

/** A code shown on the check screen. */
class ShownCode(val code: String, val expiresAt: Long, val periodMillis: Long)

/** What the check screen offers in place of a code. */
enum class PromptButton { SHOW_CODE, SHOW_NEW_CODE }

/**
 * The check screen's state (strongbox-self-test §7.1, M13; totp-codes T12, §7.6).
 *
 * @property codeShown a code of the key that passed its self-test has been shown; it enables *Confirm*.
 * @property strongBoxFailed the StrongBox key failed its self-test and the TEE key is being confirmed
 *   (R2.6): the line on the check screen and the prompt's description.
 * @property autoPromptDone the automatic prompt has started (a rotation that cancels it leaves this set,
 *   so the recreated screen offers *Show code* instead of prompting again).
 * @property lastShownAt when the last code was shown; stored as the entry's last use on save.
 */
data class CheckState(
    val code: ShownCode?,
    val expired: Boolean,
    val codeShown: Boolean,
    val strongBoxFailed: Boolean,
    val autoPromptDone: Boolean,
    val lastShownAt: Long?,
)

/** What *Confirm* and *Cancel* ask `AddCodeViewModel` to do. */
sealed interface CheckOutcome {
    /** Save the entry's key, with [lastShownAt] as its last use. */
    class Save(val lastShownAt: Long?) : CheckOutcome

    /** Delete the key, save nothing. */
    data object Discard : CheckOutcome
}

/**
 * The transitions of the check screen as pure functions (strongbox-self-test §7.1; totp-codes §7.6).
 * The view model performs the side effects each result names (prompts, the self-test, saving, leaving).
 */
object CheckFlow {

    /** Entering: no code yet, the automatic prompt to come. */
    fun enter() = CheckState(
        code = null,
        expired = false,
        codeShown = false,
        strongBoxFailed = false,
        autoPromptDone = false,
        lastShownAt = null,
    )

    /** One automatic prompt per key. */
    fun startsAutoPrompt(s: CheckState) = !s.autoPromptDone && s.code == null

    fun autoPromptStarted(s: CheckState) = s.copy(autoPromptDone = true)

    /** The prompt succeeded: show the code (the caller also clears the clipboard soon). */
    fun promptSucceeded(s: CheckState, code: ShownCode, shownAt: Long) =
        s.copy(code = code, expired = false, codeShown = true, lastShownAt = shownAt)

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

    /** The StrongBox key failed its self-test; the TEE key exists now and its automatic prompt follows (R2.6). */
    fun retryOnTee(s: CheckState) = s.copy(code = null, expired = false, strongBoxFailed = true, autoPromptDone = false)

    /** *Confirm* needs a shown code; expiry keeps it (R8.4). */
    fun confirmEnabled(s: CheckState) = s.codeShown

    /** *Confirm*; `null` while disabled. */
    fun confirmed(s: CheckState): CheckOutcome.Save? = if (confirmEnabled(s)) CheckOutcome.Save(s.lastShownAt) else null

    /** *Cancel*; always enabled. */
    fun cancelled(): CheckOutcome.Discard = CheckOutcome.Discard

    /** Back, or the app going to the background with the secret held and no prompt open (R3.2). */
    fun leave(): CheckOutcome.Discard = CheckOutcome.Discard

    /** An import result started under generation [started] is stale once [current] moved on (§7.3). */
    fun isStale(started: Int, current: Int) = started != current
}
