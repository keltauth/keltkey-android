package app.keltkey.provider

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.provider.PendingIntentHandler
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.keltkey.R
import app.keltkey.appContainer
import app.keltkey.authenticator.AuthenticatorException
import app.keltkey.authenticator.AuthenticatorException.Reason
import app.keltkey.authenticator.RegistrationDiagnostics
import app.keltkey.data.displayUser
import app.keltkey.ui.theme.KeltKeyTheme
import app.keltkey.verification.AppCheckOutcome
import app.keltkey.verification.appNotLinked
import app.keltkey.webauthn.ClientDataJson
import app.keltkey.webauthn.json.CreationOptions

/**
 * Selection phase of passkey registration (design §12.2). For a native app the order is operation → prompt →
 * download of the site's app list → check → exclusion check → store (app-check-on-use M4, T5, §5.1); every outcome
 * but the two retries deletes the generated key, except a cancellation after the row committed.
 */
class CreatePasskeyActivity : FragmentActivity() {
    private var status by mutableStateOf<ProviderStatus>(ProviderStatus.Working)
    private var pendingError: CreateCredentialException? = null
    private var job: Job? = null
    private var done = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            // Recreated mid-transaction (e.g. after process death): the request state is gone.
            finishWith(CreateCredentialCancellationException())
            return
        }
        setContent {
            KeltKeyTheme {
                ProviderStatusScreen(status) { pendingError?.let(::finishWith) }
            }
        }
        onBackPressedDispatcher.addCallback(this) { cancelRequest() }
        job = lifecycleScope.launch { register() }
    }

    /** Back press and *Cancel* of the waiting state: nothing is created afterwards, not even on a late completion. */
    private fun cancelRequest() {
        job?.cancel()
        finishWith(CreateCredentialCancellationException())
    }

    private suspend fun register() {
        try {
            val container = appContainer
            requireTeeGate(container.teeGate)           // before the request is read (tee-hardware-gate M5, T9)
            val request = PendingIntentHandler.retrieveProviderCreateCredentialRequest(intent)
                ?: throw AuthenticatorException(Reason.Internal, "no provider request")
            val calling = request.callingRequest as? CreatePublicKeyCredentialRequest
                ?: throw AuthenticatorException(Reason.Internal, "not a passkey request")

            val options = withContext(Dispatchers.Default) { CreationOptions.parse(calling.requestJson) }
            // Logged before verification, so a relay that fails it is still visible. The origin feeds
            // only this line: CallerVerifier stays the only gate (design §7.2).
            val origin = RegistrationDiagnostics.probe {
                request.callingAppInfo.getOrigin(container.allowlist.json)
            }
            Log.i(
                TAG,
                RegistrationDiagnostics.line(
                    options.rpId, request.callingAppInfo.packageName, origin,
                    calling.clientDataHash != null, options.attestationPresence, options.attestationLiteral,
                ),
            )
            val client = container.callerVerifier.verify(
                request.callingAppInfo, options.rpId, ClientDataJson.TYPE_CREATE, options.challenge,
                calling.clientDataHash,
            )
            val native = client.certSha256 != null
            val title = getString(if (native) R.string.prompt_create_app_title else R.string.prompt_create_title, client.rpId)
            val authenticator = container.authenticator
            // One loop owns every round. Two retries, each at most once and in either order: the prune re-prompt
            // on the same key (app-check-on-use T6) and the StrongBox fallback round on a new TEE key
            // (strongbox-self-test T8), confirmed by a second prompt with an explaining line.
            var prepared = authenticator.prepareRegistration(options, client, checkExclusion = !native)
            var linked = !native            // a browser needs no app check
            var teeRound = false            // StrongBox fallback used (strongbox-self-test T8)
            var reprompted = false          // prune re-prompt used (T6)
            var strongBoxLine = false       // prompt_strongbox_failed shown in this round
            var completing = false          // completeRegistration started: its finally owns the key
            var json: String
            while (true) {
                val authed = try {
                    BiometricAuth.authenticate(
                        this,
                        BiometricPrompt.CryptoObject(prepared.signature),
                        title = title,
                        subtitle = displayUser(options.userName, options.userDisplayName, getString(R.string.unnamed_account)),
                        description = if (strongBoxLine) getString(R.string.prompt_strongbox_failed) else null,
                    )
                } catch (t: Throwable) {
                    authenticator.abortRegistration(prepared)
                    throw t
                }
                try {
                    if (!linked) {
                        status = ProviderStatus.Downloading(client.rpId, onCancel = ::cancelRequest)
                        when (val o = container.appCheck.refresh(client.rpId, client.packageName, client.certSha256!!)) {
                            AppCheckOutcome.Linked -> Unit
                            AppCheckOutcome.NotLinked -> throw appNotLinked(client.packageName, client.rpId)
                            is AppCheckOutcome.Unavailable -> throw o.error
                        }
                        status = ProviderStatus.Working
                        authenticator.checkExclusion(options, client)          // throws CredentialExcluded
                        linked = true
                    }
                    currentCoroutineContext().ensureActive()
                    completing = true
                    json = authenticator.completeRegistration(prepared, authed)
                    break
                } catch (e: AuthenticatorException) {
                    completing = false
                    if (e.reason == Reason.OperationExpired && !reprompted) {   // completeRegistration kept the key
                        Log.w(TAG, "CreatePasskeyActivity: operation pruned; prompting again")
                        reprompted = true
                        strongBoxLine = false
                        prepared = authenticator.reopenRegistration(prepared)     // deletes the key itself on failure
                        continue
                    }
                    if (e.reason == Reason.StrongBoxFallback && !teeRound) {     // completeRegistration deleted the key
                        teeRound = true
                        strongBoxLine = true
                        prepared = authenticator.prepareRegistration(options, client, forceTee = true, checkExclusion = false)
                        continue
                    }
                    authenticator.abortRegistration(prepared)                     // also after a second prune
                    throw if (e.reason == Reason.OperationExpired) {
                        AuthenticatorException(Reason.Internal, "operation pruned twice", e)
                    } else {
                        e
                    }
                } catch (t: Throwable) {                                          // Cancel, back, unexpected
                    // From completeRegistration on, its finally owns the key: it deletes it unless the row committed.
                    if (!completing) authenticator.abortRegistration(prepared)
                    throw t
                }
            }

            val result = Intent()
            PendingIntentHandler.setCreateCredentialResponse(result, CreatePublicKeyCredentialResponse(json))
            done = true
            setResult(RESULT_OK, result)
            finish()
        } catch (e: CancellationException) {
            throw e
        } catch (e: AuthenticatorException) {
            fail(e)
        } catch (e: Exception) {
            fail(AuthenticatorException(Reason.Internal, "unexpected error", e))
        }
    }

    private fun fail(e: AuthenticatorException) {
        ProviderErrors.log("CreatePasskeyActivity", e)
        val exception = ProviderErrors.toCreateException(e)
        val text = ProviderErrors.message(e)
        if (text == null) {
            finishWith(exception)
        } else {
            pendingError = exception
            status = ProviderStatus.Failed(getString(text.id, *text.args.toTypedArray()))
        }
    }

    private fun finishWith(exception: CreateCredentialException) {
        if (done) return
        done = true
        val result = Intent()
        PendingIntentHandler.setCreateCredentialException(result, exception)
        setResult(RESULT_OK, result)
        finish()
    }

    private companion object {
        const val TAG = "KeltKey"
    }
}
