package app.keltkey.totp

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import app.keltkey.data.TotpRepository
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Startup cleanup of temporary aliases (totp-codes M11, T10, §5.4): deletes every `kt_` alias
 * that no `totp_entries` row names. Started once per process by `MainActivity.onCreate`, or by
 * `TeeGate.startProbe` for a provider query or selection activity (tee-hardware-gate T9);
 * [TotpImporter] awaits [done] before it creates an alias, so no key of an import in progress is
 * deleted. [done] completes in `finally`, so a failure (logged WARN) never blocks adding.
 */
class TotpKeyCleanup(
    private val keyStore: TotpKeyStore,
    private val repository: TotpRepository,
    private val scope: CoroutineScope,
) {
    val done = CompletableDeferred<Unit>()

    private val started = AtomicBoolean(false)

    /** Idempotent: only the first call launches the cleanup. */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            try {
                val named = repository.allAliases().toSet()
                val orphans = keyStore.aliases(TotpKeyStore.ALIAS_PREFIX).filter { it !in named }
                orphans.forEach { keyStore.delete(it) }
                Log.i(TAG, "TOTP: cleanup removed ${orphans.size} aliases")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "TOTP: cleanup failed; adding goes on", e)
            } finally {
                done.complete(Unit)
            }
        }
    }

    private companion object { const val TAG = "KeltKey" }
}
