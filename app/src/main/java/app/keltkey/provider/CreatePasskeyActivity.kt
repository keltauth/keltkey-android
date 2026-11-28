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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.keltkey.R
import app.keltkey.appContainer
import app.keltkey.authenticator.AuthenticatorException
import app.keltkey.authenticator.AuthenticatorException.Reason
import app.keltkey.authenticator.RegistrationDiagnostics
import app.keltkey.data.displayUser
import app.keltkey.ui.theme.KeltKeyTheme
import app.keltkey.webauthn.ClientDataJson
import app.keltkey.webauthn.json.CreationOptions

/** Selection phase of passkey registration (design §12.2). */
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
        onBackPressedDispatcher.addCallback(this) {
            job?.cancel()
            finishWith(CreateCredentialCancellationException())
        }
        job = lifecycleScope.launch { register() }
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
                consent = { rpId, pkg -> askAppCheck(this, rpId, pkg) { status = it } },
            )
            val authenticator = container.authenticator
            // At most two rounds (strongbox-self-test §5.2, T8): a StrongBox key that fails after the
            // prompt is replaced by a TEE key, confirmed by a second prompt with an explaining line.
            var prepared = authenticator.prepareRegistration(options, client)
            var second = false
            var json: String
            while (true) {
                val authed = try {
                    BiometricAuth.authenticate(
                        this,
                        BiometricPrompt.CryptoObject(prepared.signature),
                        title = getString(R.string.prompt_create_title, client.rpId),
                        subtitle = displayUser(options.userName, options.userDisplayName, getString(R.string.unnamed_account)),
                        description = if (second) getString(R.string.prompt_strongbox_failed) else null,
                    )
                } catch (t: Throwable) {
                    authenticator.abortRegistration(prepared)
                    throw t
                }
                try {
                    json = authenticator.completeRegistration(prepared, authed)
                    break
                } catch (e: AuthenticatorException) {
                    if (second || e.reason != Reason.StrongBoxFallback) throw e
                    prepared = authenticator.prepareRegistration(options, client, forceTee = true)
                    second = true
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
