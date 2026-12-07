package app.keltkey.authenticator

import android.content.Context
import android.util.Log
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import app.keltkey.BuildSecurity
import app.keltkey.authenticator.AuthenticatorException.Reason
import app.keltkey.data.AppSettings
import app.keltkey.data.CredentialEntity
import app.keltkey.data.CredentialRepository
import app.keltkey.data.inTrash
import app.keltkey.data.normalizedName
import app.keltkey.keystore.GeneratedKey
import app.keltkey.keystore.HardwareKeyStore
import app.keltkey.keystore.KeyAttestation
import app.keltkey.keystore.KeyKind
import app.keltkey.keystore.Outcome
import app.keltkey.keystore.SecurityLevel
import app.keltkey.keystore.outcomeOf
import app.keltkey.verification.VerifiedClient
import app.keltkey.webauthn.AndroidKeyAttestation
import app.keltkey.webauthn.AndroidKeyCheck
import app.keltkey.webauthn.AttestationFallback
import app.keltkey.webauthn.AttestationObject
import app.keltkey.webauthn.AttestationStatement
import app.keltkey.webauthn.AttestedCredentialData
import app.keltkey.webauthn.AuthenticatorData
import app.keltkey.webauthn.Base64Url
import app.keltkey.webauthn.CoseKey
import app.keltkey.webauthn.WebAuthn
import app.keltkey.webauthn.json.CreationOptions
import app.keltkey.webauthn.json.ResponseJson
import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec

/** Registration state between [Authenticator.prepareRegistration] and the BiometricPrompt result. */
class PreparedRegistration internal constructor(
    val options: CreationOptions,
    val client: VerifiedClient,
    internal val credentialId: ByteArray,
    internal val key: GeneratedKey,
    internal val authData: ByteArray,
    /** android-key chain (leaf first) that passed AndroidKeyAttestation.check; null → `none`. Memory only. */
    internal val x5c: List<ByteArray>?,
    /** The attestation decision taken before key generation; logged with the outcome. */
    internal val decision: AttestationDecision,
    /** Use as the BiometricPrompt CryptoObject. */
    val signature: Signature,
)

/** Assertion state between [Authenticator.prepareAssertion] and the BiometricPrompt result. */
class PreparedAssertion internal constructor(
    val row: CredentialEntity,
    val client: VerifiedClient,
    internal val authData: ByteArray,
    /** Use as the BiometricPrompt CryptoObject. */
    val signature: Signature,
)

/**
 * WebAuthn makeCredential / getAssertion logic (design §12.2, §12.3). Owns the create half of the
 * invariant "no usable credential without both a Keystore key and a row": a row is inserted only
 * after a working hardware key exists, and every failure after key generation deletes the key.
 * All work runs on [Dispatchers.IO].
 */
class Authenticator(
    private val context: Context,
    private val keyStore: HardwareKeyStore,
    private val repository: CredentialRepository,
    private val settings: AppSettings,
) {
    private val random = SecureRandom()

    // ---------------------------------------------------------------- registration

    /**
     * Generates the key and everything the prompt needs. [forceTee] puts the key into the TEE: the
     * second round of a registration whose StrongBox key failed after the prompt (strongbox-self-test T8).
     * [checkExclusion] false skips the exclusion check: a native caller gets it from [checkExclusion] after its app
     * check passed, and the TEE round has already passed it (app-check-on-use T5).
     */
    suspend fun prepareRegistration(
        options: CreationOptions,
        client: VerifiedClient,
        forceTee: Boolean = false,
        checkExclusion: Boolean = true,
    ): PreparedRegistration {
        var created: PreparedRegistration? = null
        try {
            return generateRegistrationKey(options, client, forceTee, checkExclusion) { created = it }
        } catch (e: CancellationException) {
            // Cancelled (back press) while the key was generated: withContext discards the result, so
            // delete the key here instead of leaving an unreachable Keystore entry.
            created?.let { deleteKey(it.key.alias) }
            throw e
        }
    }

    private suspend fun generateRegistrationKey(
        options: CreationOptions,
        client: VerifiedClient,
        forceTee: Boolean,
        checkExclusion: Boolean,
        onCreated: (PreparedRegistration) -> Unit,
    ): PreparedRegistration =
        withContext(Dispatchers.IO) {
            // A stale or forged create intent cannot create a passkey before acceptance (welcome-gate M5, T4).
            if (!settings.welcomeAccepted) throw AuthenticatorException(Reason.WelcomeNotAccepted, "welcome not accepted")
            // Exclusion before any key is generated, unless the caller runs it after the app check (T5).
            if (checkExclusion) throwIfExcluded(options, client)
            requireScreenLock()

            var id: ByteArray
            var alias: String
            do {
                id = ByteArray(WebAuthn.CREDENTIAL_ID_LENGTH).also(random::nextBytes)
                alias = aliasFor(Base64Url.encode(id))
            } while (keyStore.containsAlias(alias))

            // clientDataHash is already settled by CallerVerifier before key generation.
            val role = CallerRole.of(client.callerIsWebAuthnClient)
            val decision = AttestationPolicy.decide(
                options.requestedAttestation, options.attestationPresence, role, settings.sendAttestation,
            )
            Log.i(TAG, "Authenticator: decided for ${client.rpId}: role=$role, decision=$decision")
            val challenge = if (decision.attempts) client.clientDataHash else null
            // A StrongBox key whose initSignature failed is already deleted; its TEE replacement takes
            // the same alias, before the prompt (strongbox-self-test M5, T8).
            val prepared = keyedRegistration(options, client, id, alias, decision, challenge, forceTee)
                ?: keyedRegistration(options, client, id, alias, decision, challenge, forceTee = true)
                ?: error("unreachable") // with forceTee the helper returns or throws
            prepared.also(onCreated)
        }

    /**
     * Generates the key under [alias] and builds authData, the attestation and the prompt's
     * Signature. Returns null when `initSignature` failed on a new StrongBox key (not with
     * [forceTee]): the outcome is recorded and the key deleted (strongbox-self-test §5.2). Every
     * other failure deletes the key and throws.
     */
    private suspend fun keyedRegistration(
        options: CreationOptions,
        client: VerifiedClient,
        id: ByteArray,
        alias: String,
        decision: AttestationDecision,
        challenge: ByteArray?,
        forceTee: Boolean,
    ): PreparedRegistration? {
        val key = keyStore.generateCredentialKey(alias, attestationChallenge = challenge, forceTee = forceTee)

        var ok = false
        try {
            val cose = CoseKey.ec2P256(key.publicKey)
            val authData = AuthenticatorData.build(
                client.rpId, userPresent = true, userVerified = true, signCount = 0,
                attested = AttestedCredentialData(WebAuthn.aaguidBytes(BuildSecurity.AAGUID), id, cose),
            )
            val x5c: List<ByteArray>? = when (val att = key.attestation) {
                KeyAttestation.NotRequested -> null
                is KeyAttestation.Unavailable -> {
                    fallback(att.reason, client.rpId)
                    null
                }
                is KeyAttestation.Chain ->
                    when (val r = AndroidKeyAttestation.check(att.certificates, cose, client.clientDataHash)) {
                        is AndroidKeyCheck.Ok -> r.x5c
                        is AndroidKeyCheck.Failed -> {
                            fallback(r.reason, client.rpId)
                            null
                        }
                    }
            }
            val signature = try {
                keyStore.initSignature(alias)
            } catch (e: Exception) {
                if (key.securityLevel == SecurityLevel.STRONGBOX && !forceTee) {
                    keyStore.capabilities.record(KeyKind.PASSKEY, outcomeOf(e), "self-test")
                    Log.w(TAG, "Authenticator: new StrongBox key failed initSignature; regenerating in the TEE", e)
                    return null // the finally block deletes the key
                }
                if (e is AuthenticatorException) throw e
                throw AuthenticatorException(Reason.KeyGenerationFailed, "cannot initialise new key", e)
            }
            ok = true
            return PreparedRegistration(options, client, id, key, authData, x5c, decision, signature)
        } finally {
            if (!ok) deleteKey(alias)
        }
    }

    /**
     * The exclusion check of a native caller, run after its app check passed (app-check-on-use T5), so an app the
     * site does not name never learns whether an `excludeCredentials` id exists.
     * @throws AuthenticatorException CredentialExcluded.
     */
    suspend fun checkExclusion(options: CreationOptions, client: VerifiedClient) =
        withContext(Dispatchers.IO) { throwIfExcluded(options, client) }

    private suspend fun throwIfExcluded(options: CreationOptions, client: VerifiedClient) {
        if (options.excludeCredentialIds.any { isExcluded(repository.findById(it), client.rpId) }) {
            throw AuthenticatorException(Reason.CredentialExcluded, "credential excluded")
        }
    }

    /** Deletes the key of a registration whose prompt failed or was cancelled. */
    suspend fun abortRegistration(prepared: PreparedRegistration) {
        deleteKey(prepared.key.alias)
        Log.i(TAG, "Authenticator: key of an unfinished registration deleted")
    }

    /**
     * A new operation on the same key after keystore2 pruned the authorised one (app-check-on-use T6): alias,
     * credential id, authData, x5c and decision stay. On failure, also a cancellation, the key is deleted;
     * a failure throws KeyGenerationFailed.
     */
    suspend fun reopenRegistration(prepared: PreparedRegistration): PreparedRegistration {
        try {
            val signature = withContext(Dispatchers.IO) { keyStore.initSignature(prepared.key.alias) }
            return PreparedRegistration(
                prepared.options, prepared.client, prepared.credentialId, prepared.key, prepared.authData,
                prepared.x5c, prepared.decision, signature,
            )
        } catch (e: CancellationException) {
            deleteKey(prepared.key.alias)
            throw e
        } catch (e: Exception) {
            deleteKey(prepared.key.alias)
            Log.e(TAG, "Authenticator: cannot open a new operation on the new key", e)
            throw AuthenticatorException(Reason.KeyGenerationFailed, "cannot reopen the new key", e)
        }
    }

    /**
     * Signs with the [authedSignature] returned by BiometricPrompt, self-tests, stores the row, returns JSON.
     * Owns the key from its call on: the finally deletes it on every failure and cancellation before the row
     * commits, except after a pruned operation, which keeps the key for the re-prompt (app-check-on-use T6, §5.2).
     */
    suspend fun completeRegistration(prepared: PreparedRegistration, authedSignature: Signature): String {
        val key = prepared.key
        var ok = false        // set inside NonCancellable right after insertReplacing commits
        var keepKey = false   // set by the OperationExpired branch (T6)
        try {
            return withContext(Dispatchers.IO) {
                val sig = try {
                    authedSignature.run {
                        update(prepared.authData)
                        update(prepared.client.clientDataHash)
                        sign()
                    }
                } catch (e: Exception) {
                    // Before useTimeFailure, so a pruned operation never changes the StrongBox state.
                    if (keyStore.isOperationExpired(e)) {
                        keepKey = true
                        throw AuthenticatorException(Reason.OperationExpired, "operation pruned", e)
                    }
                    useTimeFailure(key, e)
                }
                // Self-test against the public key exactly as encoded in authData.
                // `sig` is also the android-key attStmt "sig".
                val verified = try {
                    Signature.getInstance(HardwareKeyStore.SIGNATURE_ALGORITHM).run {
                        initVerify(publicKeyFromAuthData(prepared.authData, prepared.credentialId.size))
                        update(prepared.authData)
                        update(prepared.client.clientDataHash)
                        verify(sig)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Authenticator: self-test raised", e)
                    false
                }
                // T16: a debug-only fault switch fails the self-test of a StrongBox key.
                if (!verified || (key.securityLevel == SecurityLevel.STRONGBOX && keyStore.capabilities.selfTestFault)) {
                    useTimeFailure(key, null)
                }
                if (key.securityLevel == SecurityLevel.STRONGBOX) {
                    keyStore.capabilities.record(KeyKind.PASSKEY, Outcome.PASSED, "self-test")
                }

                val statement = prepared.x5c?.let { AttestationStatement.AndroidKey(sig, it) } ?: AttestationStatement.None
                val attestationObject = AttestationObject.build(prepared.authData, statement)
                // Same client object as at the decision, so the role cannot diverge from it.
                val role = CallerRole.of(prepared.client.callerIsWebAuthnClient)
                // Derived from the statement actually returned, so the row and the response agree.
                val tag = AttestationPolicy.tag(role, statement is AttestationStatement.AndroidKey)

                val credentialId = Base64Url.encode(prepared.credentialId)
                val rpName = prepared.options.rpName ?: prepared.client.rpId
                val row = CredentialEntity(
                    credentialId = credentialId,
                    keystoreAlias = key.alias,
                    rpId = prepared.client.rpId,
                    rpName = rpName,
                    userHandle = prepared.options.userId,
                    userName = prepared.options.userName,
                    userDisplayName = prepared.options.userDisplayName,
                    createdAt = System.currentTimeMillis(),
                    lastUsedAt = null,
                    signCount = 0,
                    securityLevel = key.securityLevel,
                    aaguid = BuildSecurity.AAGUID.toString(),
                    attestation = tag,
                    displayName = normalizedName(prepared.client.rpId, rpName), // D2: the exact stored rp_id/rp_name
                    icon = null, // only on the user's request: the list of missing site icons or a tap (network-on-request M2, M3)
                    deletedAt = null, // a new passkey is never in the trash
                )
                try {
                    // Once the transaction commits (and has replaced older rows for this account) the
                    // new key must survive a late cancellation, so mark success inside NonCancellable.
                    withContext(NonCancellable) {
                        repository.insertReplacing(row)
                        ok = true
                    }
                } catch (e: Exception) {
                    throw AuthenticatorException(Reason.Internal, "cannot store credential", e)
                }
                Log.i(
                    TAG,
                    "Authenticator: registered ${credentialId.take(8)} for ${row.rpId} (${key.securityLevel}), " +
                        "credProps=${prepared.options.credPropsRequested}, " +
                        "requested=${prepared.options.requestedAttestation}, role=$role, " +
                        "decision=${prepared.decision}, attestation=${statement.fmt}" +
                        ((statement as? AttestationStatement.AndroidKey)?.let { " (x5c=${it.x5c.size})" } ?: "") +
                        ", tag=$tag",
                )
                val json = ResponseJson.registration(
                    prepared.credentialId, prepared.client.clientDataJson, attestationObject,
                    prepared.authData, key.publicKey, prepared.options.credPropsRequested,
                )
                notePasskeyAdded() // after commit and JSON; the icon offer's trigger (network-on-request T1)
                json
            }
        } finally {
            // Outside withContext, so it also runs when the job was cancelled before the IO block started.
            if (!ok && !keepKey) deleteKey(key.alias)
        }
    }

    /** Counts the new passkey for the icon offer (network-on-request §3.1); never fails or delays registration. */
    private fun notePasskeyAdded() {
        try {
            settings.notePasskeyAdded()
        } catch (e: Exception) {
            Log.w(TAG, "Authenticator: could not count the new passkey", e)
        }
    }

    /** android-key could not be produced; the registration answers `none`. Logs the reason class only. */
    private fun fallback(reason: AttestationFallback, rpId: String) {
        Log.w(TAG, "Authenticator: android-key unavailable ($reason) for $rpId; answering none")
    }

    /**
     * A new key failed its sign or self-test after the prompt (strongbox-self-test M5, T8). A
     * StrongBox key records the outcome ([cause]'s, or FAILED_FINAL for a self-test that did not
     * verify) and throws [Reason.StrongBoxFallback], so the caller prepares a TEE key and prompts
     * again; any other key throws KeyGenerationFailed (R2.5). The caller's finally block deletes the key.
     */
    private fun useTimeFailure(key: GeneratedKey, cause: Throwable?): Nothing {
        if (key.securityLevel == SecurityLevel.STRONGBOX) {
            keyStore.capabilities.record(KeyKind.PASSKEY, cause?.let(::outcomeOf) ?: Outcome.FAILED_FINAL, "self-test")
            Log.w(TAG, "Authenticator: new StrongBox key failed its first use; a TEE key follows", cause)
            throw AuthenticatorException(Reason.StrongBoxFallback, "StrongBox key failed its first use", cause)
        }
        Log.e(TAG, "Authenticator: new ${key.securityLevel} key failed its first use", cause)
        throw AuthenticatorException(Reason.KeyGenerationFailed, "new key failed its first use", cause)
    }

    // ---------------------------------------------------------------- assertion

    suspend fun prepareAssertion(row: CredentialEntity, client: VerifiedClient): PreparedAssertion =
        withContext(Dispatchers.IO) {
            if (row.inTrash) throw AuthenticatorException(Reason.CredentialNotFound, "credential is in the trash")
            requireScreenLock()
            val signature = keyStore.initSignature(row.keystoreAlias)
            // Incremented before the prompt: atomic, never goes backwards; a cancel only leaves a gap.
            val count = repository.nextSignCount(row.credentialId)
            val authData = AuthenticatorData.build(
                client.rpId, userPresent = true, userVerified = true, signCount = count, attested = null,
            )
            PreparedAssertion(row, client, authData, signature)
        }

    suspend fun completeAssertion(prepared: PreparedAssertion, authedSignature: Signature): String =
        withContext(Dispatchers.IO) {
            val current = repository.findById(prepared.row.credentialId)
            if (current == null || current.inTrash) {
                throw AuthenticatorException(Reason.CredentialNotFound, "credential deleted or trashed during the prompt")
            }
            val der = try {
                authedSignature.run {
                    update(prepared.authData)
                    update(prepared.client.clientDataHash)
                    sign()
                }
            } catch (e: Exception) {
                if (keyStore.isOperationExpired(e)) throw AuthenticatorException(Reason.OperationExpired, "operation pruned", e)
                throw AuthenticatorException(Reason.Internal, "signing failed", e)
            }
            try {
                repository.touch(prepared.row.credentialId, System.currentTimeMillis())
            } catch (e: Exception) {
                Log.w(TAG, "Authenticator: cannot record last use of ${prepared.row.credentialId.take(8)}", e)
            }
            ResponseJson.assertion(
                Base64Url.decode(prepared.row.credentialId), prepared.client.clientDataJson,
                prepared.authData, der, prepared.row.userHandle,
            )
        }

    // ---------------------------------------------------------------- helpers

    private fun requireScreenLock() {
        val status = BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
        if (status != BiometricManager.BIOMETRIC_SUCCESS) {
            throw AuthenticatorException(Reason.NoScreenLock, "no usable screen lock (status $status)")
        }
    }

    private suspend fun deleteKey(alias: String) =
        withContext(NonCancellable + Dispatchers.IO) { keyStore.delete(alias) }

    /** Rebuilds the P-256 public key from the COSE x/y bytes inside create authData. */
    private fun publicKeyFromAuthData(authData: ByteArray, credentialIdLength: Int): PublicKey {
        val coseStart = 32 + 1 + 4 + 16 + 2 + credentialIdLength
        val x = BigInteger(1, authData.copyOfRange(coseStart + 10, coseStart + 42))
        val y = BigInteger(1, authData.copyOfRange(coseStart + 45, coseStart + 77))
        val params = AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }
            .getParameterSpec(ECParameterSpec::class.java)
        return KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(ECPoint(x, y), params))
    }

    companion object {
        private const val TAG = "KeltKey"

        fun aliasFor(credentialId: String) = "kk_$credentialId"
    }
}
