package app.keltkey.keystore

import app.keltkey.authenticator.AuthenticatorException
import app.keltkey.authenticator.AuthenticatorException.Reason

/** Result of the attempt loop. When it is returned, a key exists under the alias. */
internal class AttemptResult(val strongBox: Boolean, val attested: Boolean)

/** Logging hooks; HardwareKeyStore implements them with android.util.Log. Must not throw. */
internal interface KeyGenerationEvents {
    /** An attempt with the attestation challenge failed at this level; the same level is retried without it. */
    fun attestedAttemptFailed(strongBox: Boolean, e: Exception)

    /**
     * The StrongBox attempt without challenge failed, with any exception (strongbox-self-test T7);
     * the TEE is tried next. [e] goes to the caller, which records its outcome.
     */
    fun strongBoxFallback(e: Exception)

    /** The TEE attempt without challenge failed; registration fails with KeyGenerationFailed. */
    fun teeFailed(e: Exception)
}

/**
 * Generates a key in the order StrongBox+challenge → StrongBox → TEE+challenge → TEE
 * (android-key-attestation design §5.2). A failed attested attempt retries the same level without
 * the challenge; every failure of the StrongBox attempt without challenge moves on to the TEE
 * (strongbox-self-test T7). [attempt] generates a key and throws on failure. [delete] removes a
 * partial key and never throws. Throws AuthenticatorException(KeyGenerationFailed) if the TEE
 * attempt without challenge fails.
 */
internal fun runKeyGenerationAttempts(
    wantStrongBox: Boolean,
    challenge: ByteArray?,
    attempt: (strongBox: Boolean, challenge: ByteArray?) -> Unit,
    delete: () -> Unit,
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
            if (strongBox) {
                events.strongBoxFallback(e)
                continue
            }
            events.teeFailed(e)
            throw AuthenticatorException(Reason.KeyGenerationFailed, "key generation failed", e)
        }
    }
    error("unreachable") // the TEE iteration always returns or throws
}
