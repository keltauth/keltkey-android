package net.keltsch.keltkey.favicon

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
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
        scope.launch {
            try {
                when (val o = fetcher.fetch(rpId)) {
                    is FaviconOutcome.Found ->
                        if (repository.setIcon(credentialId, o.icon.png) == 0) {
                            Log.i(TAG, "Favicon: ${credentialId.take(8)} gone; icon for $rpId discarded")
                        } else {
                            Log.i(TAG, "Favicon: $rpId from ${o.source}, ${o.icon.width}x${o.icon.height}, ${o.icon.png.size} B")
                        }
                    is FaviconOutcome.NotFound ->
                        Log.i(TAG, "Favicon: none for $rpId: " + o.attempts.joinToString { "${it.source}@${it.host}: ${it.reason}" })
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Favicon: fetch for $rpId failed", e)
            }
        }
    }

    private companion object {
        const val TAG = "KeltKey"
    }
}
