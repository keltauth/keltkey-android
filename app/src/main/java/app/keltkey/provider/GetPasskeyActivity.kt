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
import androidx.credentials.GetCredentialResponse
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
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
import app.keltkey.data.displayUser
import app.keltkey.ui.theme.KeltKeyTheme
import app.keltkey.verification.AppCheckOutcome
import app.keltkey.verification.appNotLinked
import app.keltkey.webauthn.ClientDataJson
import app.keltkey.webauthn.json.RequestOptions

/**
 * Selection phase of passkey sign-in (design §12.3). For a native app the order is operation → prompt → download of
 * the site's app list → check against the new list → sign (app-check-on-use M4, T5, §5.1).
 */
class GetPasskeyActivity : FragmentActivity() {
    private var status by mutableStateOf<ProviderStatus>(ProviderStatus.Working)
    private var pendingError: GetCredentialException? = null
    private var job: Job? = null
    private var done = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            finishWith(GetCredentialCancellationException())
            return
        }
        setContent {
            KeltKeyTheme {
                ProviderStatusScreen(status) { pendingError?.let(::finishWith) }
            }
        }
        onBackPressedDispatcher.addCallback(this) { cancelRequest() }
        job = lifecycleScope.launch { signIn() }
    }

    /** Back press and *Cancel* of the waiting state: nothing is signed afterwards, not even on a late completion. */
    private fun cancelRequest() {
        job?.cancel()
        finishWith(GetCredentialCancellationException())
    }

    private suspend fun signIn() {
        try {
            val container = appContainer
            requireTeeGate(container.teeGate)           // before the request is read (tee-hardware-gate M5, T9)
            val request = PendingIntentHandler.retrieveProviderGetCredentialRequest(intent)
                ?: throw AuthenticatorException(Reason.Internal, "no provider request")
            val passkeyOptions = request.credentialOptions.filterIsInstance<GetPublicKeyCredentialOption>()
            if (passkeyOptions.isEmpty()) throw AuthenticatorException(Reason.Internal, "no passkey option")

            val credentialId = intent.getStringExtra(PendingIntents.EXTRA_CREDENTIAL_ID)
                ?: throw AuthenticatorException(Reason.CredentialNotFound, "no credential id extra")
            val row = withContext(Dispatchers.IO) { container.repository.findById(credentialId) }
                ?: throw AuthenticatorException(Reason.CredentialNotFound, "no row for the credential id")

            // Prefer the option naming this credential's rpId; the verified rpId decides below.
            val option = passkeyOptions.firstOrNull { o ->
                runCatching { RequestOptions.parse(o.requestJson).rpId }.getOrNull() == row.rpId
            } ?: passkeyOptions.first()
            val options = withContext(Dispatchers.Default) { RequestOptions.parse(option.requestJson) }

            val client = container.callerVerifier.verify(
                request.callingAppInfo, options.rpId, ClientDataJson.TYPE_GET, options.challenge,
                option.clientDataHash,
            )
            if (client.rpId != row.rpId) {
                throw AuthenticatorException(Reason.OriginMismatch, "verified rpId does not match credential")
            }
            if (options.allowCredentialIds.isNotEmpty() && row.credentialId !in options.allowCredentialIds) {
                throw AuthenticatorException(Reason.CredentialNotFound, "credential not in allowCredentials")
            }

            val native = client.certSha256 != null
            val title = getString(if (native) R.string.prompt_get_app_title else R.string.prompt_get_title, client.rpId)
            val authenticator = container.authenticator
            var linked = !native            // a browser needs no app check
            var reprompted = false          // prune re-prompt used (app-check-on-use T6)
            var json: String
            while (true) {
                val prepared = authenticator.prepareAssertion(row, client)        // a new operation each round
                val authed = BiometricAuth.authenticate(
                    this,
                    BiometricPrompt.CryptoObject(prepared.signature),
                    title = title,
                    subtitle = row.displayUser(getString(R.string.unnamed_account)),
                )
                if (!linked) {
                    status = ProviderStatus.Downloading(client.rpId, onCancel = ::cancelRequest)
                    when (val o = container.appCheck.refresh(client.rpId, client.packageName, client.certSha256!!)) {
                        AppCheckOutcome.Linked -> Unit
                        AppCheckOutcome.NotLinked -> throw appNotLinked(client.packageName, client.rpId)
                        is AppCheckOutcome.Unavailable -> throw o.error
                    }
                    status = ProviderStatus.Working
                    linked = true
                }
                currentCoroutineContext().ensureActive()
                try {
                    json = authenticator.completeAssertion(prepared, authed)
                    break
                } catch (e: AuthenticatorException) {
                    if (e.reason != Reason.OperationExpired) throw e
                    if (reprompted) throw AuthenticatorException(Reason.Internal, "operation pruned twice", e)
                    Log.w(TAG, "GetPasskeyActivity: operation pruned; prompting again")
                    reprompted = true
                }
            }

            val result = Intent()
            PendingIntentHandler.setGetCredentialResponse(result, GetCredentialResponse(PublicKeyCredential(json)))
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
        ProviderErrors.log("GetPasskeyActivity", e)
        val exception = ProviderErrors.toGetException(e)
        val text = ProviderErrors.message(e)
        if (text == null) {
            finishWith(exception)
        } else {
            pendingError = exception
            status = ProviderStatus.Failed(getString(text.id, *text.args.toTypedArray()))
        }
    }

    private fun finishWith(exception: GetCredentialException) {
        if (done) return
        done = true
        val result = Intent()
        PendingIntentHandler.setGetCredentialException(result, exception)
        setResult(RESULT_OK, result)
        finish()
    }

    private companion object {
        const val TAG = "KeltKey"
    }
}
