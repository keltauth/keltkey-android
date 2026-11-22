package app.keltkey.ui.credentials

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import app.keltkey.data.AppSettings
import app.keltkey.data.CredentialRepository
import app.keltkey.favicon.FaviconService
import app.keltkey.keystore.HardwareKeyStore

/** An open list of missing site icons: its sites, fixed when it opened, and the rpIds ticked now (network-on-request M2). */
class PasskeyIconOffer(val sites: List<OfferSite>, val selected: Set<String>)

/**
 * The icon Snackbar and the list of missing site icons (network-on-request M2, T2, §3.2). Activity-scoped, so a
 * rotation keeps a due Snackbar, an open dialog and its ticks. [resumed] decides the Snackbar at every resume of
 * `MainActivity`; only [open] (*Show*) opens the dialog; [snackbarEnded] is the only writer of
 * [AppSettings.iconSnackbarShown]; the dialog's ticks are never stored, and every closing drops them.
 */
class PasskeyIconOfferViewModel(
    private val repository: CredentialRepository,
    private val keyStore: HardwareKeyStore,
    private val settings: AppSettings,
    private val favicons: FaviconService,
) : ViewModel() {
    private val refreshes = MutableStateFlow(0)

    /** The eligible passkeys' sites; null until first read. Every Room emission recomputes it. */
    val sites: StateFlow<List<OfferSite>?> =
        combine(repository.observeAll(), refreshes) { rows, _ ->
            iconOfferSites(
                rows.map {
                    OfferCandidate(
                        credentialId = it.credentialId,
                        rpId = it.rpId,
                        hasIcon = it.icon != null,
                        inTrash = it.deletedAt != null,
                        hasKey = keyStore.containsAlias(it.keystoreAlias),
                    )
                },
            )
        }
            .flowOn(Dispatchers.IO)
            .catch {
                Log.w(TAG, "Passkey icon offer: cannot read passkeys", it)
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _snackbar = MutableStateFlow<Long?>(null)

    /** The [AppSettings.passkeysAdded] value of a due Snackbar, or null. */
    val snackbar: StateFlow<Long?> = _snackbar.asStateFlow()

    private val _offer = MutableStateFlow<PasskeyIconOffer?>(null)

    /** The open dialog, or null. */
    val offer: StateFlow<PasskeyIconOffer?> = _offer.asStateFlow()

    /** Every resume of `MainActivity`: re-reads the passkeys and decides the Snackbar. */
    fun resumed() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                refreshes.update { it + 1 }
                if (_snackbar.value != null) return@launch
                val added = settings.passkeysAdded
                if (!snackbarDue(added, settings.iconSnackbarShown)) return@launch
                // No eligible passkey: nothing shown, nothing written, so the Snackbar stays due (R1.3).
                if (sites.filterNotNull().first().isNotEmpty()) _snackbar.value = added
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Passkey icon offer: check failed", e)
            }
        }
    }

    /** Time-out, swipe or *Show*: the Snackbar ends until more passkeys are added. */
    fun snackbarEnded(added: Long) {
        _snackbar.value = null
        Log.i(TAG, "Passkey icon offer: snackbar ended")
        viewModelScope.launch(Dispatchers.IO) {
            if (settings.iconSnackbarShown < added) settings.iconSnackbarShown = added
        }
    }

    /** *Show*, in the Snackbar or in Settings: opens the dialog with the current eligible passkeys, every site ticked. */
    fun open() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (_offer.value != null) return@launch
                val current = sites.filterNotNull().first()
                if (current.isEmpty()) {
                    Log.i(TAG, "Passkey icon offer: nothing to show")
                    return@launch
                }
                _offer.value = PasskeyIconOffer(current, current.map { it.rpId }.toSet())
                Log.i(TAG, "Passkey icon offer: opened (${current.size} sites)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Passkey icon offer: open failed", e)
            }
        }
    }

    /** A site's row: ticks or clears [rpId]; an rpId that is not in the list changes nothing. */
    fun toggleSite(rpId: String) {
        _offer.update { o ->
            if (o == null || o.sites.none { it.rpId == rpId }) o
            else PasskeyIconOffer(o.sites, toggleSite(o.selected, rpId))
        }
    }

    /** The row *All*: ticks every site, or clears every site while all are ticked. */
    fun toggleAll() {
        _offer.update { o -> o?.let { PasskeyIconOffer(it.sites, toggleAll(it.sites, it.selected)) } }
    }

    /** *Download (n)*: one download per ticked site (T3). */
    fun download() {
        val offer = _offer.value ?: return
        _offer.value = null
        val ticked = offer.sites.filter { it.rpId in offer.selected }
        if (ticked.isEmpty()) return
        Log.i(TAG, "Passkey icon offer: download (${ticked.size} of ${offer.sites.size} sites)")
        viewModelScope.launch(Dispatchers.IO) {
            for (site in ticked) {
                favicons.fetchOnce(site.rpId, site.credentialIds.first(), LABEL) { png ->
                    site.credentialIds.sumOf { repository.setIcon(it, png) }
                }
            }
        }
    }

    /** *Cancel*, back or an outside tap: nothing downloaded, nothing written. */
    fun dismiss() {
        val offer = _offer.value ?: return
        _offer.value = null
        Log.i(TAG, "Passkey icon offer: closed (${offer.sites.size} sites)")
    }

    private companion object {
        const val TAG = "KeltKey"
        const val LABEL = "Favicon offer"
    }
}
