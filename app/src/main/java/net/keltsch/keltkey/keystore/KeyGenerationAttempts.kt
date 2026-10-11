package net.keltsch.keltkey.keystore

import net.keltsch.keltkey.authenticator.AuthenticatorException
import net.keltsch.keltkey.authenticator.AuthenticatorException.Reason

/** Result of the attempt loop. When it is returned, a key exists under the alias. */
internal class AttemptResult(val strongBox: Boolean, val attested: Boolean)

/** Logging hooks; HardwareKeyStore implements them with android.util.Log. Must not throw. */
internal interface KeyGenerationEvents {
    /** An attempt with the attestation challenge failed at this level; the same level is retried without it. */
    fun attestedAttemptFailed(strongBox: Boolean, e: Exception)

    /** A StrongBox attempt without challenge failed with a level failure; the TEE is tried next. */
    fun strongBoxFallback(e: Exception)

    /** The TEE attempt without challenge failed; registration fails with KeyGenerationFailed. */
    fun teeFailed(e: Exception)
}

/**
 * Generates a key in the order StrongBox+challenge → StrongBox → TEE+challenge → TEE (design §5.2).
 * [attempt] generates a key and throws on failure. [delete] removes a partial key and never throws.
 * [isStrongBoxLevelFailure] decides whether a no-challenge StrongBox failure moves on to the TEE.
 * Throws AuthenticatorException(KeyGenerationFailed) if the TEE attempt without challenge fails;
 * rethrows any other exception from a no-challenge StrongBox attempt unchanged (after delete).
 */
internal fun runKeyGenerationAttempts(
    wantStrongBox: Boolean,
    challenge: ByteArray?,
    attempt: (strongBox: Boolean, challenge: ByteArray?) -> Unit,
    delete: () -> Unit,
    isStrongBoxLevelFailure: (Exception) -> Boolean,
    events: KeyGenerationEvents,
): AttemptResult {
    val levels = if (wantStrongBox) listOf(true, false) else listOf(false)
    for (strongBox in levels) {
        if (challenge != null) {
            try {
                attempt(strongBox, challenge)
                return AttemptResult(strongBox, attested = true)
            } catch (e: Exception) { // any failure, see design §5.1
                events.attestedAttemptFailed(strongBox, e)
                delete()
            }
        }
        try {
            attempt(strongBox, null)
            return AttemptResult(strongBox, attested = false)
        } catch (e: Exception) {
            delete()
            if (strongBox && isStrongBoxLevelFailure(e)) {
                events.strongBoxFallback(e)
                continue
            }
            if (strongBox) throw e
            events.teeFailed(e)
            throw AuthenticatorException(Reason.KeyGenerationFailed, "key generation failed", e)
        }
    }
    error("unreachable") // the TEE iteration always returns or throws
}
