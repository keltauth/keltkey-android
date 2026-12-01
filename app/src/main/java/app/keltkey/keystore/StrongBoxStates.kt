package app.keltkey.keystore

import app.keltkey.totp.TotpAlgorithm

/**
 * The StrongBox states and their rules (strongbox-self-test M1–M3, M8, M10; T1, T3; §3.1, §3.3).
 * Pure Kotlin without an `android.*` import, so it is JVM-tested.
 */

/** The four kinds of key whose StrongBox support is tracked (M1). */
enum class KeyKind {
    PASSKEY, HMAC_SHA1, HMAC_SHA256, HMAC_SHA512;

    companion object
}

/** The key kind of a TOTP entry's HMAC key. */
fun KeyKind.Companion.of(alg: TotpAlgorithm): KeyKind = when (alg) {
    TotpAlgorithm.SHA1 -> KeyKind.HMAC_SHA1
    TotpAlgorithm.SHA256 -> KeyKind.HMAC_SHA256
    TotpAlgorithm.SHA512 -> KeyKind.HMAC_SHA512
}

/** StrongBox support of one key kind, persisted per device (M1). */
enum class StrongBoxState { UNKNOWN, SUPPORTED, NOT_SUPPORTED }

/** Result of one StrongBox self-test, probe or StrongBox error (M2, M3). */
enum class Outcome { PASSED, FAILED_FINAL, FAILED_TRANSIENT }

object CapabilityRules {
    /** M2: only an unknown state moves; a transient failure never moves it. */
    fun next(state: StrongBoxState, outcome: Outcome): StrongBoxState = when {
        state != StrongBoxState.UNKNOWN -> state
        outcome == Outcome.PASSED -> StrongBoxState.SUPPORTED
        outcome == Outcome.FAILED_FINAL -> StrongBoxState.NOT_SUPPORTED
        else -> StrongBoxState.UNKNOWN
    }

    /** M8: an OS change retests what was not supported; supported stays. */
    fun afterOsChange(state: StrongBoxState): StrongBoxState =
        if (state == StrongBoxState.NOT_SUPPORTED) StrongBoxState.UNKNOWN else state

    /** M10: *Retest* sets every state back to unknown. */
    fun afterRetest(state: StrongBoxState): StrongBoxState = StrongBoxState.UNKNOWN

    /** M4: StrongBox is tried while not NOT_SUPPORTED, on a phone with StrongBox. */
    fun triesStrongBox(hasStrongBox: Boolean, state: StrongBoxState): Boolean =
        hasStrongBox && state != StrongBoxState.NOT_SUPPORTED

    /** R1.4: a StrongBox failure while SUPPORTED is a hardware defect, logged at WARN. */
    fun isDefect(state: StrongBoxState, outcome: Outcome): Boolean =
        state == StrongBoxState.SUPPORTED && outcome != Outcome.PASSED
}

/**
 * T3: true when [isTransient] answers true for [e] or one of its first 5 causes (6 levels, like the
 * `code(e)` helpers). A `null` answer counts as not transient.
 */
internal fun transientInChain(e: Throwable, isTransient: (Throwable) -> Boolean?): Boolean {
    var t: Throwable? = e
    repeat(6) {
        val current = t ?: return false
        if (isTransient(current) == true) return true
        t = current.cause
    }
    return false
}

/**
 * True when [codeOf] returns [expected] for [e] or one of its first five causes (app-check-on-use T6): the chain walk of
 * [transientInChain] for one numeric Keystore error code, such as `KeyStoreException.ERROR_KEY_OPERATION_EXPIRED`.
 */
internal fun expiredInChain(e: Throwable, expected: Int, codeOf: (Throwable) -> Int?): Boolean {
    var t: Throwable? = e
    repeat(6) {
        val current = t ?: return false
        if (codeOf(current) == expected) return true
        t = current.cause
    }
    return false
}
