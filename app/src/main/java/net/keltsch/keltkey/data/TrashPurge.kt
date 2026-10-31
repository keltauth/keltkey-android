package net.keltsch.keltkey.data

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Final deletion of expired ghosts (passkey-trash M10), passkeys and TOTP codes in one run
 * (totp-codes T28), each in its own `try` so a failure in one does not stop the other. Never throws; logs.
 */
class TrashPurge(
    private val repository: CredentialRepository,
    private val totpRepository: TotpRepository,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val lock = Mutex()

    suspend fun run(): Unit = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                val ids = repository.purgeExpired(clock())
                if (ids.isNotEmpty()) Log.i(TAG, "Trash: purged ${ids.joinToString { it.take(8) }}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Trash: purge failed; the next run retries", e)
            }
            try {
                val ids = totpRepository.purgeExpired(clock())
                if (ids.isNotEmpty()) Log.i(TAG, "Trash: code purged ${ids.joinToString { it.take(8) }}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Trash: code purge failed; the next run retries", e)
            }
        }
    }

    /** Fire-and-forget on the app-lifetime scope. */
    fun runAsync() {
        scope.launch { run() }
    }

    private companion object { const val TAG = "KeltKey" }
}
