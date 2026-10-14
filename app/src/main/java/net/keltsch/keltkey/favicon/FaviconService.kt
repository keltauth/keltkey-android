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
 * The one background favicon attempt after a registration (favicon-display-name D9, T3, design §6.8).
 * Never throws into the caller; logs hosts only, never paths or queries.
 */
class FaviconService(
    private val fetcher: FaviconFetcher,
    private val repository: CredentialRepository,
    private val scope: CoroutineScope,
) {
    /** Returns at once; the fetch runs on [scope]. */
    fun fetchAfterRegistration(credentialId: String, rpId: String) {
        scope.launch { attempt(credentialId, rpId, REGISTRATION) }
    }

    /**
     * One manual refresh of a passkey's icon (favicon-manual-refresh M1, T3). Suspends until the
     * attempt is over, so the caller can show a spinner for exactly that long; never throws into the
     * caller; reports the outcome only to logcat, like the registration path (M5).
     *
     * NonCancellable: [FaviconFetcher.fetch] is blocking and not cooperatively cancellable, so
     * cancelling the caller would not stop the network work — it would only throw away an icon that
     * may already be decoded. The write therefore always happens, and the icon shows up the next time
     * the passkey is displayed (T3).
     */
    suspend fun refresh(credentialId: String, rpId: String) {
        withContext(Dispatchers.IO + NonCancellable) { attempt(credentialId, rpId, REFRESH) }
    }

    /** Fetch, store a Found, log the outcome. [label] names the path in logcat (T4). */
    private suspend fun attempt(credentialId: String, rpId: String, label: String) {
        try {
            when (val o = fetcher.fetch(rpId)) {
                is FaviconOutcome.Found ->
                    if (repository.setIcon(credentialId, o.icon.png) == 0) {
                        Log.i(TAG, "$label: ${credentialId.take(8)} gone; icon for $rpId discarded")
                    } else {
                        Log.i(TAG, "$label: $rpId from ${o.source}, ${o.icon.width}x${o.icon.height}, ${o.icon.png.size} B")
                    }
                // No write, ever: a failed attempt leaves the stored icon untouched (M7, T11).
                is FaviconOutcome.NotFound ->
                    Log.i(TAG, "$label: none for $rpId: " + o.attempts.joinToString { "${it.source}@${it.host}: ${it.reason}" })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "$label: fetch for $rpId failed", e)
        }
    }

    private companion object {
        const val TAG = "KeltKey"
        const val REGISTRATION = "Favicon"
        const val REFRESH = "Favicon refresh"
    }
}
