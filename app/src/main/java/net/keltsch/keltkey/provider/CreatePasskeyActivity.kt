package net.keltsch.keltkey.provider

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
import net.keltsch.keltkey.R
import net.keltsch.keltkey.appContainer
import net.keltsch.keltkey.authenticator.AuthenticatorException
import net.keltsch.keltkey.authenticator.AuthenticatorException.Reason
import net.keltsch.keltkey.authenticator.RegistrationDiagnostics
import net.keltsch.keltkey.data.displayUser
import net.keltsch.keltkey.ui.theme.KeltKeyTheme
import net.keltsch.keltkey.webauthn.ClientDataJson
import net.keltsch.keltkey.webauthn.json.CreationOptions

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
            val request = PendingIntentHandler.retrieveProviderCreateCredentialRequest(intent)
                ?: throw AuthenticatorException(Reason.Internal, "no provider request")
            val calling = request.callingRequest as? CreatePublicKeyCredentialRequest
                ?: throw AuthenticatorException(Reason.Internal, "not a passkey request")
            val container = appContainer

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
            val authenticator = container.authenticator
            val prepared = authenticator.prepareRegistration(options, client)
            val authed = try {
                BiometricAuth.authenticate(
                    this,
                    BiometricPrompt.CryptoObject(prepared.signature),
                    title = getString(R.string.prompt_create_title, client.rpId),
                    subtitle = displayUser(options.userName, options.userDisplayName, getString(R.string.unnamed_account)),
                )
            } catch (t: Throwable) {
                authenticator.abortRegistration(prepared)
                throw t
            }
            val json = authenticator.completeRegistration(prepared, authed)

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
        val message = ProviderErrors.message(e.reason)
        if (message == null) {
            finishWith(exception)
        } else {
            pendingError = exception
            status = ProviderStatus.Failed(getString(message))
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
