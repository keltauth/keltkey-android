package net.keltsch.keltkey.favicon

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.keltsch.keltkey.data.CredentialRepository

/**
 * The background favicon attempts after a registration or a code's domain change, and the manual
 * refreshes (favicon-display-name D9, T3, design §6.8; totp-codes T20). The write is a parameter,
 * so passkeys and TOTP codes share one attempt. Never throws into the caller; logs hosts only,
 * never paths or queries.
 */
class FaviconService(
    private val fetcher: FaviconFetcher,
    private val repository: CredentialRepository,
    private val scope: CoroutineScope,
) {
    /** Returns at once; the fetch runs on [scope]. */
    fun fetchAfterRegistration(credentialId: String, rpId: String) {
        fetchOnce(rpId, credentialId, REGISTRATION) { repository.setIcon(credentialId, it) }
    }

    /**
     * One manual refresh of a passkey's icon (favicon-manual-refresh M1, T3). Suspends until the
     * attempt is over, so the caller can show a spinner for exactly that long; never throws into the
     * caller; reports the outcome only to logcat, like the registration path (M5).
     */
    suspend fun refresh(credentialId: String, rpId: String) {
        refresh(rpId, credentialId, REFRESH) { repository.setIcon(credentialId, it) }
    }

    /**
     * One background attempt for [host] on behalf of the entry [entryId] (logged by its first 8
     * characters); [store] writes a found icon and returns the updated row
     * count (0 = the entry is gone). Returns at once; the fetch runs on [scope].
     */
    fun fetchOnce(host: String, entryId: String, label: String, store: suspend (ByteArray) -> Int) {
        scope.launch { attempt(host, entryId, label, store) }
    }

    /**
     * One manual refresh for [host] on behalf of [entryId], written by [store]. Suspends until the attempt is over.
     *
     * NonCancellable: [FaviconFetcher.fetch] is blocking and not cooperatively cancellable, so
     * cancelling the caller would not stop the network work — it would only throw away an icon that
     * may already be decoded. The write therefore always happens, and the icon shows up the next time
     * the entry is displayed (T3).
     */
    suspend fun refresh(host: String, entryId: String, label: String, store: suspend (ByteArray) -> Int) {
        withContext(Dispatchers.IO + NonCancellable) { attempt(host, entryId, label, store) }
    }

    /**
     * The user's answer to a TOTP code's icon dialog (totp-codes M48), in one job, in this order: first
     * [setDomain] writes the domain (which clears the icon), then, if [download], the picture at
     * [imageUrl] or else [iconHost]'s favicon is fetched once and written by [store]. So the downloaded
     * image wins over the new domain; a later manual refresh uses the domain.
     */
    fun applyCodeIconOffer(
        entryId: String,
        imageUrl: String?,
        iconHost: String,
        download: Boolean,
        setDomain: (suspend () -> Int)?,
        store: suspend (ByteArray) -> Int,
    ) {
        scope.launch {
            try {
                setDomain?.invoke()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "$CODE_OFFER: domain of ${entryId.take(8)} not set", e)
            }
            if (!download) return@launch
            if (imageUrl == null) {
                attempt(iconHost, entryId, CODE_OFFER, store)
            } else {
                attemptImage(java.net.URI(imageUrl), entryId, store)
            }
        }
    }

    /** As [attempt], for one picture address. */
    private suspend fun attemptImage(url: java.net.URI, entryId: String, store: suspend (ByteArray) -> Int) {
        val host = url.host.orEmpty()
        try {
            when (val o = withContext(Dispatchers.IO) { fetcher.fetchImage(url) }) {
                is FaviconOutcome.Found ->
                    if (store(o.icon.png) == 0) {
                        Log.i(TAG, "$CODE_OFFER: ${entryId.take(8)} gone; image from $host discarded")
                    } else {
                        Log.i(TAG, "$CODE_OFFER: image from $host, ${o.icon.width}x${o.icon.height}, ${o.icon.png.size} B")
                    }
                is FaviconOutcome.NotFound ->
                    Log.i(TAG, "$CODE_OFFER: no image from $host: " + o.attempts.joinToString { it.reason })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "$CODE_OFFER: image fetch from $host failed", e)
        }
    }

    /** Fetch, store a Found, log the outcome. [label] names the path in logcat (T4). */
    private suspend fun attempt(host: String, entryId: String, label: String, store: suspend (ByteArray) -> Int) {
        try {
            when (val o = fetcher.fetch(host)) {
                is FaviconOutcome.Found ->
                    if (store(o.icon.png) == 0) {
                        Log.i(TAG, "$label: ${entryId.take(8)} gone; icon for $host discarded")
                    } else {
                        Log.i(TAG, "$label: $host from ${o.source}, ${o.icon.width}x${o.icon.height}, ${o.icon.png.size} B")
                    }
                // No write, ever: a failed attempt leaves the stored icon untouched (M7, T11).
                is FaviconOutcome.NotFound ->
                    Log.i(TAG, "$label: none for $host: " + o.attempts.joinToString { "${it.source}@${it.host}: ${it.reason}" })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "$label: fetch for $host failed", e)
        }
    }

    private companion object {
        const val TAG = "KeltKey"
        const val REGISTRATION = "Favicon"
        const val REFRESH = "Favicon refresh"
        const val CODE_OFFER = "Icon offer"
    }
}
