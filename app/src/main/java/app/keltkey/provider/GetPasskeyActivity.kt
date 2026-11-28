package app.keltkey.provider

import android.content.Intent
import android.os.Bundle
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.keltkey.R
import app.keltkey.appContainer
import app.keltkey.authenticator.AuthenticatorException
import app.keltkey.authenticator.AuthenticatorException.Reason
import app.keltkey.data.displayUser
import app.keltkey.ui.theme.KeltKeyTheme
import app.keltkey.webauthn.ClientDataJson
import app.keltkey.webauthn.json.RequestOptions

/** Selection phase of passkey sign-in (design §12.3). */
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
        onBackPressedDispatcher.addCallback(this) {
            job?.cancel()
            finishWith(GetCredentialCancellationException())
        }
        job = lifecycleScope.launch { signIn() }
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
                consent = { rpId, pkg -> askAppCheck(this, rpId, pkg) { status = it } },
            )
            if (client.rpId != row.rpId) {
                throw AuthenticatorException(Reason.OriginMismatch, "verified rpId does not match credential")
            }
            if (options.allowCredentialIds.isNotEmpty() && row.credentialId !in options.allowCredentialIds) {
                throw AuthenticatorException(Reason.CredentialNotFound, "credential not in allowCredentials")
            }

            val authenticator = container.authenticator
            val prepared = authenticator.prepareAssertion(row, client)
            val authed = BiometricAuth.authenticate(
                this,
                BiometricPrompt.CryptoObject(prepared.signature),
                title = getString(R.string.prompt_get_title, client.rpId),
                subtitle = row.displayUser(getString(R.string.unnamed_account)),
            )
            val json = authenticator.completeAssertion(prepared, authed)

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
}
