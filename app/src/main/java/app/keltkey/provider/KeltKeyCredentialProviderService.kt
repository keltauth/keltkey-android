package app.keltkey.provider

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
import app.keltkey.R
import app.keltkey.appContainer
import app.keltkey.data.displayUser
import app.keltkey.data.inTrash
import app.keltkey.keystore.TeeGateState
import app.keltkey.verification.isRpIdAllowed
import app.keltkey.verification.singleSignerSha256
import app.keltkey.webauthn.json.CreationOptions
import app.keltkey.webauthn.json.RequestOptions
import app.keltkey.webauthn.json.RpIdValidator
import java.net.URI
import java.time.Instant

/**
 * Query phase (design §12.1): fast, no crypto, no UI, no network, no user auth. Only passkey
 * requests get entries; every other option type is ignored. Both queries run on the IO scope: the
 * create query reads the welcome acceptance (welcome-gate-info-page T3), and both read the TEE gate
 * (tee-hardware-gate M5, T9), which answers nothing while it is closed.
 *
 * A native caller sees a site's passkeys only when the site's cached app list names it (app-check-on-use M1, T7);
 * otherwise it gets nothing, byte for byte the answer for a site without a passkey, sent before the site's rows are
 * read, and the notifier runs only afterwards (M2). The entries set neither `isAutoSelectAllowed` nor
 * `BiometricPromptData` (M9): the selection activity must always run, because it performs the use-time app check.
 *
 * A caller that sets an origin is a browser. A browser not on the trusted-browser list gets nothing in the query
 * phase, the same answer before any row is read, and after the answer the untrusted-browser notification if KeltKey
 * holds a passkey the request could use (global-addresses-and-unlisted-origins M7, M8). Its origin is never read
 * or logged. The create query is unchanged (T10).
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
                // A missing rp.id is fine here; an unparsable request, or an rpId the caller may not use, is malformed.
                val wellFormed = passkey != null && runCatching { CreationOptions.peekRpId(passkey.requestJson) }
                    .map { rpId -> rpId == null || rpIdAllowed(rpId, originHost(request.callingAppInfo, appContainer.allowlist.json)) }
                    .getOrDefault(false)
                val teeGateClosed = passkey != null && wellFormed && readTeeGate() == TeeGateState.CLOSED
                val accepted = passkey != null && wellFormed && !teeGateClosed && readWelcomeAccepted()
                when (createOffer(passkey != null, wellFormed, teeGateClosed, accepted)) {
                    CreateOffer.NOT_PASSKEY -> Log.d(TAG, "Service: ignoring non-passkey create request")
                    CreateOffer.MALFORMED -> Log.w(TAG, "Service: malformed create request; no entry")
                    CreateOffer.TEE_GATE_CLOSED -> Log.i(TAG, "Service: TEE gate closed; no create entry")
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

    /**
     * tee-hardware-gate T9: the gate's state, read anew per query; TESTING starts the probe, and the query
     * never waits for it. Unreadable counts as CLOSED.
     */
    private fun readTeeGate(): TeeGateState = runCatching {
        val gate = appContainer.teeGate
        val bypass = gate.bypassed()
        gate.state(bypass).also { if (it == TeeGateState.TESTING) gate.startProbe() }
    }.getOrElse { Log.w(TAG, "Service: TEE gate unreadable; treating it as closed", it); TeeGateState.CLOSED }

    private fun readWelcomeAccepted(): Boolean = runCatching { appContainer.settings.welcomeAccepted }
        .getOrElse { Log.w(TAG, "Service: welcome state unreadable; no create entry", it); false }

    override fun onBeginGetCredentialRequest(
        request: BeginGetCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginGetCredentialResponse, GetCredentialException>,
    ) {
        val job = scope.launch {
            if (readTeeGate() == TeeGateState.CLOSED) {
                Log.i(TAG, "Service: TEE gate closed; no sign-in entries")
                callback.onResult(BeginGetCredentialResponse())
                return@launch
            }
            // Never lets the purge break the listing (passkey-trash M10, §5.3).
            runCatching { appContainer.trashPurge.runAsync() }
                .onFailure { Log.w(TAG, "Service: trash purge not started", it) }
            val listing = try {
                entriesFor(request)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Service: listing credentials failed", e)
                callback.onError(GetCredentialUnknownException("KeltKey could not read its credentials"))
                return@launch
            }
            try {
                callback.onResult(BeginGetCredentialResponse(credentialEntries = listing.entries))
            } catch (e: Exception) {
                Log.e(TAG, "Service: answering the sign-in request failed", e)
                return@launch
            }
            // After the answer, so neither the answer nor its timing depends on a passkey existing (M2).
            // Never onError after onResult: a failure here is only logged.
            val unnamed = listing.unnamed
            if (unnamed != null && unnamed.requests.isNotEmpty()) {
                runCatching {
                    appContainer.appCheckNotifier.afterUnnamedQuery(unnamed.packageName, unnamed.certSha256, unnamed.requests)
                }.onFailure { Log.w(TAG, "AppCheck: notification failed", it) }
            }
            val untrustedBrowser = listing.untrustedBrowser
            if (untrustedBrowser != null) {
                runCatching {
                    appContainer.appCheckNotifier.afterUntrustedBrowserQuery(untrustedBrowser.packageName, untrustedBrowser.requests)
                }.onFailure { Log.w(TAG, "AppCheck: notification failed", it) }
            }
        }
        cancellationSignal.setOnCancelListener { job.cancel() }
    }

    /** The sites an unnamed native caller asked for, handed to the notifier after the answer (§4). */
    private class Unnamed(val packageName: String, val certSha256: ByteArray, val requests: List<AppCheckNotifier.UnnamedRequest>)

    /** The sites a browser not on the trusted-browser list asked for, handed to the notifier after the answer (M8). */
    private class UntrustedBrowser(val packageName: String, val requests: List<AppCheckNotifier.UnnamedRequest>)

    private class QueryResult(val entries: List<CredentialEntry>, val unnamed: Unnamed?, val untrustedBrowser: UntrustedBrowser?)

    private suspend fun entriesFor(request: BeginGetCredentialRequest): QueryResult {
        val container = appContainer
        val unnamedAccount = getString(R.string.unnamed_account)
        val icon = Icon.createWithResource(this, R.mipmap.ic_launcher)
        val entries = mutableListOf<CredentialEntry>()
        // The caller's facts, once per request (app-check-on-use §4, T7; global-addresses-and-unlisted-origins T5).
        val info = request.callingAppInfo
        val origin = info?.let { i -> originCheck(i.isOriginPopulated()) { i.getOrigin(container.allowlist.json) } }
        val browserHost = (origin as? OriginCheck.Listed)?.origin?.let(::validatedHost)
        val certSha256 = if (info != null && origin == OriginCheck.NoOrigin) singleSignerSha256(info) else null
        // T9: the origin of an unlisted browser is never read, so never logged.
        if (info != null) {
            when (origin) {
                OriginCheck.Unlisted -> Log.i(
                    TAG, "Service: ${info.packageName} set an origin but is not on the trusted-browser list; no entries",
                )
                OriginCheck.Unreadable -> Log.e(TAG, "Service: trusted-browser list unreadable; no entries for ${info.packageName}")
                else -> Unit
            }
        }
        val requests = mutableListOf<AppCheckNotifier.UnnamedRequest>()
        val browserRequests = mutableListOf<AppCheckNotifier.UnnamedRequest>()
        var noInfoLogged = false
        for (option in request.beginGetCredentialOptions) {
            if (option !is BeginGetPublicKeyCredentialOption) continue
            // Lenient, display-only rpId resolution; the selection phase verifies the caller.
            val parsed = runCatching { RequestOptions.parse(option.requestJson) }.getOrNull() ?: continue
            val rpId = parsed.rpId ?: browserHost ?: continue
            if (!rpIdAllowed(rpId, browserHost)) continue

            // Read only for a native caller with one signer: the cache, no network (M1).
            val cachedAllows = info != null && origin == OriginCheck.NoOrigin && certSha256 != null &&
                container.appCheck.cachedAllows(rpId, info.packageName, certSha256)
            when (queryListing(origin, certSha256 != null, cachedAllows)) {
                Listing.LIST -> Unit
                Listing.NOTHING -> {
                    if (info == null) {
                        if (!noInfoLogged) Log.i(TAG, "Service: no callingAppInfo; native caller cannot be checked")
                        noInfoLogged = true
                    } else if (origin == OriginCheck.NoOrigin) {
                        Log.i(TAG, "Service: ${info.packageName} has not exactly one signer; no entry")
                    }
                    continue
                }
                Listing.NOTHING_NOTIFY_IF_HELD -> {
                    // No row is read before the answer (M2).
                    Log.i(TAG, "Service: ${info?.packageName} not named by $rpId's cached list; no entry")
                    requests += AppCheckNotifier.UnnamedRequest(rpId, parsed.allowCredentialIds)
                    continue
                }
                Listing.NOTHING_NOTIFY_BROWSER_IF_HELD -> {
                    // No row is read before the answer (M7).
                    browserRequests += AppCheckNotifier.UnnamedRequest(rpId, parsed.allowCredentialIds)
                    continue
                }
            }

            val rows = container.repository.findByRpId(rpId)
                .filter { !it.inTrash } // ghosts are never offered, purge or not (passkey-trash M11)
                .filter { row ->
                    container.keyStore.containsAlias(row.keystoreAlias).also { present ->
                        if (!present) Log.w(TAG, "Service: hiding ${row.credentialId.take(8)}: Keystore key missing")
                    }
                }
                .filter { parsed.allowCredentialIds.isEmpty() || it.credentialId in parsed.allowCredentialIds }

            rows.mapTo(entries) { row ->
                // Never setIsAutoSelectAllowed(true) nor setBiometricPromptData(…) (app-check-on-use M9): the use-time
                // app check in the selection activity depends on the activity always running.
                PublicKeyCredentialEntry.Builder(
                    this, row.displayUser(unnamedAccount), PendingIntents.get(this, row.credentialId), option,
                )
                    .setDisplayName(row.userDisplayName.ifBlank { null })
                    .setLastUsedTime(row.lastUsedAt?.let(Instant::ofEpochMilli))
                    .setIcon(icon)
                    .build()
            }
        }
        val unnamed = if (info != null && certSha256 != null && requests.isNotEmpty()) {
            Unnamed(info.packageName, certSha256, requests)
        } else {
            null
        }
        val untrustedBrowser = if (info != null && browserRequests.isNotEmpty()) {
            UntrustedBrowser(info.packageName, browserRequests)
        } else {
            null
        }
        return QueryResult(entries, unnamed, untrustedBrowser)
    }

    private fun originHost(info: CallingAppInfo?, allowlist: String): String? = runCatching {
        val origin = info?.getOrigin(allowlist) ?: return null
        validatedHost(origin)
    }.getOrNull()

    /** The origin's host if it is a valid rpId; null otherwise. */
    private fun validatedHost(origin: String): String? =
        runCatching { URI(origin).host?.let(RpIdValidator::validate) }.getOrNull()

    /** CallerVerifier's public-suffix rule (design §9), so no entry is offered for a request it would refuse. */
    private fun rpIdAllowed(rpId: String, browserHost: String?): Boolean =
        isRpIdAllowed(rpId, browserHost, appContainer.publicSuffixes)
            .also { if (!it) Log.w(TAG, "Service: rpId is a public suffix; no entry") }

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
