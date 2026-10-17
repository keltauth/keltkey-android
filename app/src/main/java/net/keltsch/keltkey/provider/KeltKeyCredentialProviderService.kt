package net.keltsch.keltkey.provider

import android.graphics.drawable.Icon
import android.os.CancellationSignal
import android.os.OutcomeReceiver
import android.util.Log
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.CreateCredentialUnknownException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.provider.BeginCreateCredentialRequest
import androidx.credentials.provider.BeginCreateCredentialResponse
import androidx.credentials.provider.BeginCreatePublicKeyCredentialRequest
import androidx.credentials.provider.BeginGetCredentialRequest
import androidx.credentials.provider.BeginGetCredentialResponse
import androidx.credentials.provider.BeginGetPublicKeyCredentialOption
import androidx.credentials.provider.CallingAppInfo
import androidx.credentials.provider.CreateEntry
import androidx.credentials.provider.CredentialEntry
import androidx.credentials.provider.CredentialProviderService
import androidx.credentials.provider.ProviderClearCredentialStateRequest
import androidx.credentials.provider.PublicKeyCredentialEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import net.keltsch.keltkey.R
import net.keltsch.keltkey.appContainer
import net.keltsch.keltkey.data.displayUser
import net.keltsch.keltkey.data.inTrash
import net.keltsch.keltkey.webauthn.json.CreationOptions
import net.keltsch.keltkey.webauthn.json.RequestOptions
import net.keltsch.keltkey.webauthn.json.RpIdValidator
import java.net.URI
import java.time.Instant

/**
 * Query phase (design §12.1): fast, no crypto, no UI, no network, no user auth. Only passkey
 * requests get entries; every other option type is ignored. Both queries run on the IO scope: the
 * create query reads the welcome acceptance (welcome-gate-info-page T3).
 */
class KeltKeyCredentialProviderService : CredentialProviderService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBeginCreateCredentialRequest(
        request: BeginCreateCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginCreateCredentialResponse, CreateCredentialException>,
    ) {
        val job = scope.launch {
            try {
                val passkey = request as? BeginCreatePublicKeyCredentialRequest
                // A missing rp.id is fine here; only an unparsable request is malformed.
                val wellFormed = passkey != null && runCatching { CreationOptions.peekRpId(passkey.requestJson) }.isSuccess
                val accepted = passkey != null && wellFormed && readWelcomeAccepted()
                when (createOffer(passkey != null, wellFormed, accepted)) {
                    CreateOffer.NOT_PASSKEY -> Log.d(TAG, "Service: ignoring non-passkey create request")
                    CreateOffer.MALFORMED -> Log.w(TAG, "Service: malformed create request; no entry")
                    CreateOffer.NOT_ACCEPTED -> Log.i(TAG, "Service: welcome not accepted; no create entry")
                    CreateOffer.ENTRY -> {
                        callback.onResult(BeginCreateCredentialResponse(createEntries = listOf(createEntry())))
                        return@launch
                    }
                }
                callback.onResult(BeginCreateCredentialResponse())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Service: answering create request failed", e)
                callback.onError(CreateCredentialUnknownException("KeltKey could not answer the create request"))
            }
        }
        cancellationSignal.setOnCancelListener { job.cancel() }
    }

    private fun createEntry(): CreateEntry =
        CreateEntry.Builder(getString(R.string.app_name), PendingIntents.create(this))
            .setDescription(getString(R.string.create_entry_description))
            .setIcon(Icon.createWithResource(this, R.mipmap.ic_launcher))
            .build()

    private fun readWelcomeAccepted(): Boolean = runCatching { appContainer.settings.welcomeAccepted }
        .getOrElse { Log.w(TAG, "Service: welcome state unreadable; no create entry", it); false }

    override fun onBeginGetCredentialRequest(
        request: BeginGetCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginGetCredentialResponse, GetCredentialException>,
    ) {
        val job = scope.launch {
            // Never lets the purge break the listing (passkey-trash M10, §5.3).
            runCatching { appContainer.trashPurge.runAsync() }
                .onFailure { Log.w(TAG, "Service: trash purge not started", it) }
            try {
                callback.onResult(BeginGetCredentialResponse(credentialEntries = entriesFor(request)))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Service: listing credentials failed", e)
                callback.onError(GetCredentialUnknownException("KeltKey could not read its credentials"))
            }
        }
        cancellationSignal.setOnCancelListener { job.cancel() }
    }

    private suspend fun entriesFor(request: BeginGetCredentialRequest): List<CredentialEntry> {
        val container = appContainer
        val unnamed = getString(R.string.unnamed_account)
        val icon = Icon.createWithResource(this, R.mipmap.ic_launcher)
        val entries = mutableListOf<CredentialEntry>()
        for (option in request.beginGetCredentialOptions) {
            if (option !is BeginGetPublicKeyCredentialOption) continue
            // Lenient, display-only rpId resolution; the selection phase verifies the caller.
            val parsed = runCatching { RequestOptions.parse(option.requestJson) }.getOrNull() ?: continue
            val rpId = parsed.rpId ?: originHost(request.callingAppInfo, container.allowlist.json) ?: continue

            val rows = container.repository.findByRpId(rpId)
                .filter { !it.inTrash } // ghosts are never offered, purge or not (passkey-trash M11)
                .filter { row ->
                    container.keyStore.containsAlias(row.keystoreAlias).also { present ->
                        if (!present) Log.w(TAG, "Service: hiding ${row.credentialId.take(8)}: Keystore key missing")
                    }
                }
                .filter { parsed.allowCredentialIds.isEmpty() || it.credentialId in parsed.allowCredentialIds }

            rows.mapTo(entries) { row ->
                PublicKeyCredentialEntry.Builder(
                    this, row.displayUser(unnamed), PendingIntents.get(this, row.credentialId), option,
                )
                    .setDisplayName(row.userDisplayName.ifBlank { null })
                    .setLastUsedTime(row.lastUsedAt?.let(Instant::ofEpochMilli))
                    .setIcon(icon)
                    .build()
            }
        }
        return entries
    }

    private fun originHost(info: CallingAppInfo?, allowlist: String): String? = runCatching {
        val origin = info?.getOrigin(allowlist) ?: return null
        URI(origin).host?.let(RpIdValidator::validate)
    }.getOrNull()

    override fun onClearCredentialStateRequest(
        request: ProviderClearCredentialStateRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<Void?, ClearCredentialException>,
    ) {
        callback.onResult(null)
    }

    private companion object {
        const val TAG = "KeltKey"
    }
}
