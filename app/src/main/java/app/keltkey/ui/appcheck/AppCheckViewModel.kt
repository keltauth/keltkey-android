package app.keltkey.ui.appcheck

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import app.keltkey.provider.AppCheckNotifier
import app.keltkey.verification.AppCheck
import app.keltkey.verification.AppCheckNotifications
import app.keltkey.verification.AppCheckOutcome
import app.keltkey.verification.PendingApp

/**
 * The Check dialog (app-check-on-use M12, T10, §7.3), activity-scoped so a rotation keeps it. It opens only for the
 * token of a stored pending list and keeps that list as its snapshot: *Download* and *Reject* act only on the
 * snapshot's sites, so a site an app asks for while the dialog is open stays pending and is notified again.
 */
class AppCheckViewModel(
    private val notifications: AppCheckNotifications,
    private val appCheck: AppCheck,
    private val notifier: AppCheckNotifier,
) : ViewModel() {
    private val _state = MutableStateFlow<AppCheckDialogModel?>(null)
    val state: StateFlow<AppCheckDialogModel?> = _state.asStateFlow()

    /** The pending list as it was when the dialog opened; null while closed. */
    var snapshot: PendingApp? = null
        private set

    private var downloads: Job? = null

    /** Opens the dialog for [token] from KeltKey's own notification intent; anything else opens nothing. */
    fun open(token: String?) {
        if (_state.value != null) {
            Log.i(TAG, "AppCheck: a Check dialog is already open") // the notification stays: it is not auto-cancelled
            return
        }
        val app = token?.let(notifications::pendingByToken)
        if (app == null) {
            Log.i(TAG, "AppCheck: no pending list for the intent")
            return
        }
        snapshot = app
        notifier.cancelShown(app.packageName) // also covers a tap on the action
        _state.value = AppCheckDialogModel.Explain(app.sites, app.more)
    }

    /** Downloads the app lists of all the snapshot's sites, at most 4 at a time, then shows one result per site. */
    fun download() {
        val app = snapshot ?: return
        val explain = _state.value as? AppCheckDialogModel.Explain ?: return
        _state.value = next(explain, AppCheckEvent.Download)
        val cert = hexBytes(app.certSha256)
        downloads = viewModelScope.launch {
            val gate = Semaphore(4)
            val results = coroutineScope {
                app.sites.map { site -> async { gate.withPermit { site to check(site, app.packageName, cert) } } }.awaitAll()
            }
            notifications.resolve(app.packageName, app.token, leaving(results), clearMore = app.more)
            notifier.mark(app.packageName, alert = false, ifShown = true)
            _state.value = next(_state.value, AppCheckEvent.Outcomes(results.toMap()))
        }
    }

    private suspend fun check(site: String, packageName: String, cert: ByteArray): SiteResult = try {
        when (appCheck.refresh(site, packageName, cert)) {
            AppCheckOutcome.Linked -> SiteResult.LINKED
            AppCheckOutcome.NotLinked -> SiteResult.NOT_LINKED
            is AppCheckOutcome.Unavailable -> SiteResult.UNAVAILABLE
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "AppCheck: check of $site failed", e)
        SiteResult.UNAVAILABLE // stays pending
    }

    /** Removes the snapshot's sites from the pending list without downloading; no rejection is stored (M12). */
    fun reject() {
        val app = snapshot ?: return
        if (_state.value !is AppCheckDialogModel.Explain) return
        notifications.resolve(app.packageName, app.token, app.sites.toSet(), clearMore = app.more)
        notifier.mark(app.packageName, alert = false, ifShown = true)
        _state.value = next(_state.value, AppCheckEvent.Reject)
        snapshot = null
    }

    /** Back, a tap outside or *OK*: closes; a running download is cancelled and the pending list stays as it was. */
    fun close() {
        downloads?.cancel()
        downloads = null
        _state.value = next(_state.value, AppCheckEvent.Close)
        snapshot = null
    }

    private companion object {
        const val TAG = "KeltKey"

        fun hexBytes(hex: String): ByteArray = ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }
}
