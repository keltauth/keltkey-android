package app.keltkey.ui.codes

import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.keltkey.R
import app.keltkey.data.TotpChannel
import app.keltkey.keystore.HardwareCapabilities
import app.keltkey.provider.UserConfirmed
import app.keltkey.totp.Collect
import app.keltkey.totp.EntryText
import app.keltkey.totp.ExportCollection
import app.keltkey.totp.MigrationPart
import app.keltkey.totp.PendingEntry
import app.keltkey.totp.PictureText
import app.keltkey.totp.ScannedText
import app.keltkey.totp.SelfTest
import app.keltkey.totp.TotpImporter
import app.keltkey.totp.TotpKeyException
import app.keltkey.totp.TotpSource
import app.keltkey.totp.counterBytes
import app.keltkey.totp.expiresAt
import app.keltkey.totp.timeStep
import app.keltkey.totp.truncate
import javax.crypto.Mac

/**
 * A message of the add, check and import screens (totp-codes §13). [toList] leaves the add screens for the
 * Codes list (the Welcome gate refused, the check key vanished, or an export was not imported).
 */
class AddError(@param:StringRes val text: Int, val toList: Boolean)

/**
 * Adding a code (totp-codes §7; strongbox-self-test §7): the import of a scanned, typed or linked entry,
 * the pending entry between its import and its save, its self-test after the first prompt, the check
 * screen's [CheckFlow] state (totp-codes T12), and an export's collection, its wait for the StrongBox probe,
 * its import screen and its confirmed import (import-confirmation M1, M3, T3, T7, §4). Activity-scoped:
 * `MainActivity` creates it with `by viewModels`, so a rotation keeps the pending entry and the check
 * state, and `onStop`, the check prompt and the `FLAG_SECURE` expression reach this instance. Never
 * saved state: a process death loses the pending entry, and the next start removes its aliases (M11).
 *
 * **Leaving while an import runs (§7.3, R4.7).** Each import is its own [viewModelScope] job. Back increments [generation] and never cancel a running import, because cancelling would
 * leave the Keystore call half done. An import that returns under an older generation is stale: its
 * pending entry goes straight to `discard` and never becomes [pending].
 */
class AddCodeViewModel(
    private val importer: TotpImporter,
    /** The StrongBox states a complete export waits for (import-confirmation T7, §4.3). */
    private val capabilities: HardwareCapabilities,
    /** Whether the StrongBox probe runs: `StrongBoxProbe.running`. */
    private val probeRunning: StateFlow<Boolean>,
    /** Reads one received picture (§6.6): `QrImageReader.read`. */
    private val readPicture: suspend (Uri) -> PictureText,
    /** KeltKey's package name: a picture URI of KeltKey's own authorities is never opened (§7.7). */
    private val ownPackage: String,
    /** After *Confirm* saved [PendingEntry]: `MainActivity` fetches a typed entry's site icon (§10.4). */
    private val onSaved: (PendingEntry) -> Unit,
    /** The user's ticked choices of an icon offer (M48): `MainActivity` hands them to `FaviconService`. */
    private val applyIconOffer: (IconOffer, download: Boolean, setDomain: Boolean) -> Unit,
    private val wallClock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    /** Incremented by back; an import started under an older value is stale. Main thread. */
    var generation: Int = 0
        private set

    private val _pending = MutableStateFlow<PendingEntry?>(null)

    /**
     * The entry between its import and its save; the check screen shows while it is set (§7.1;
     * strongbox-self-test §7.2).
     */
    val pending: StateFlow<PendingEntry?> = _pending.asStateFlow()

    private val _check = MutableStateFlow<CheckState?>(null)

    /** The check screen's state (§7.6), set together with [pending]. */
    val check: StateFlow<CheckState?> = _check.asStateFlow()

    /** Whether the check screen shows a code (T16); an expired check code does not count. */
    val showsCode: StateFlow<Boolean> = _check.map { it?.code != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _busy = MutableStateFlow(false)

    /** An import or a save is running: the progress indicator, and the buttons that would start another. */
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _scan = MutableStateFlow<ScanState?>(null)

    /** The camera screen's result (§7.3); null while it scans. Reset when the camera screen is left. */
    val scan: StateFlow<ScanState?> = _scan.asStateFlow()

    private val _received = MutableStateFlow<Received?>(null)

    /** The result screen's state after received pictures or a link (§7.7); the result screen shows only while it is set. */
    val received: StateFlow<Received?> = _received.asStateFlow()

    /**
     * The export being collected, with its secrets (import-confirmation T3, T6, §4.1): a plain field, not saved
     * state. Switching add screens keeps an incomplete one ([changeAddScreen]); [leave], a single code, a part of
     * another export and the confirmed import end it. Main thread.
     */
    private var collection: ExportCollection? = null

    private var collectionCount = 0

    /** The id a confirmation is bound to (import-confirmation T11). */
    private fun newCollectionId() = "export-${++collectionCount}"

    private val _importState = MutableStateFlow<ImportState?>(null)

    /** The import screen's state (import-confirmation T1, §4.1); the import screen shows while it is set. */
    val importState: StateFlow<ImportState?> = _importState.asStateFlow()

    /** A save is running; [leave] then leaves its key to it. Main thread. */
    private var saving = false

    private val _afterSave = MutableStateFlow<AfterSave?>(null)

    /**
     * The dialog after a code was saved (M42, M48): the delete-the-picture reminder and the icon offer.
     * It stays until [afterSaveAnswered], across app switches and rotations; never saved state.
     */
    val afterSave: StateFlow<AfterSave?> = _afterSave.asStateFlow()

    /**
     * *OK* in the after-save dialog: applies the ticked choices of the icon offer (M48); nothing
     * ticked fetches and writes nothing.
     */
    fun afterSaveAnswered(download: Boolean, setDomain: Boolean) {
        val a = _afterSave.value ?: return
        _afterSave.value = null
        val offer = a.offer ?: return
        if (download || (setDomain && offer.domain != null)) applyIconOffer(offer, download, setDomain && offer.domain != null)
    }

    private fun showAfterSave(id: String, reminder: Reminder, offer: IconOffer?) {
        if (reminder != Reminder.NONE || offer != null) _afterSave.value = AfterSave(id, reminder, offer)
    }

    private val _saved = MutableStateFlow<String?>(null)

    /**
     * The id of the entry *Confirm* just saved, set after [afterSave], until [savedSeen]
     * (talkback-focus-after-prompt T3, §6.3): `MainActivity` brings its row in view (saved-code-in-view M1) and
     * moves TalkBack's focus to it. Set also
     * when the user left during the save; never saved state.
     */
    val saved: StateFlow<String?> = _saved.asStateFlow()

    /** `MainActivity` has taken [saved]. */
    fun savedSeen() {
        _saved.value = null
    }

    private val _error = MutableStateFlow<AddError?>(null)

    /** The message to show once (§13); [errorShown] clears it. */
    val error: StateFlow<AddError?> = _error.asStateFlow()

    /**
     * The text screen's secret field. Held here rather than in saved state, so a rotation keeps it
     * without the secret ever entering a `Bundle`; cleared after the import and when the text screen is
     * left (§5.1, §7.4).
     */
    var secretText by mutableStateOf("")

    fun errorShown() {
        _error.value = null
    }

    /**
     * *Continue* on the text screen (§7.4): imports [source] for the check screen. `importForCheck`
     * zeroes the secret on every failure and hands it to the pending entry on success; the start is
     * undispatched, so the import is entered before anything can cancel this job. The secret field is
     * cleared once the import started.
     */
    fun startTyped(source: TotpSource, domain: String?) {
        if (_busy.value) {
            source.secret.destroy()
            return
        }
        importForCheck(source, domain) { _error.value = it }
        secretText = ""
    }

    /**
     * Imports a scanned, typed or linked [source] in a job of its own (§7.3); a result of an older
     * [generation] is discarded. [onFailed] gets the message of a failure that still applies.
     */
    private fun importForCheck(source: TotpSource, domain: String?, onFailed: (AddError) -> Unit) {
        val started = generation
        _busy.value = true
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            val result = try {
                importer.importForCheck(source, domain)
            } catch (e: TotpKeyException) {
                // TotpKeyStore and TotpImporter logged the cause.
                if (!CheckFlow.isStale(started, generation)) {
                    _busy.value = false
                    val error = importError(e.reason)
                    // The route goes to the list without leave(), so the collection ends here (import-confirmation §4.2).
                    if (error.toList) dropCollection("left")
                    onFailed(error)
                }
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "TOTP: import for the check screen failed (${e.javaClass.simpleName})")
                if (!CheckFlow.isStale(started, generation)) {
                    _busy.value = false
                    onFailed(AddError(R.string.code_error_import, toList = false))
                }
                return@launch
            }
            if (CheckFlow.isStale(started, generation)) {
                Log.i(TAG, "TOTP: import finished after the user left; discarding it")
                importer.discard(result)
                return@launch
            }
            _busy.value = false
            _scan.value = null
            _received.value = null
            // A single code reaching the check screen ends an export's collection (import-confirmation T6).
            dropCollection("single code")
            _importState.value = null
            _pending.value = result
            _check.value = CheckFlow.enter()
        }
    }

    /**
     * A QR text from the camera screen (§7.3), through [dispatch] with the channel `CAMERA`. Ignored
     * while a result shows or an import runs. The text is never logged or kept.
     */
    fun onScanned(text: String) {
        if (_scan.value != null || _busy.value) return
        dispatch(text, TotpChannel.CAMERA) { _scan.value = it }
    }

    /**
     * The one dispatcher for a camera scan, a decoded picture and a link (§7.3, §7.7), by
     * [ScannedText.classify]: a TOTP code goes to the check screen, also from a link (strongbox-self-test
     * M14), an export part is collected ([collectPart], import-confirmation M3, M4), anything else is a message. [sink] is the screen state it writes: the camera's [scan], or
     * [received] for pictures and links. The text is never logged or kept.
     */
    private fun dispatch(text: String, channel: TotpChannel, sink: (ScanState?) -> Unit) {
        val scanned = ScannedText.classify(text, channel)
        Log.i(TAG, "TOTP: scanned ${scanned.javaClass.simpleName}")
        val link = channel == TotpChannel.SHARED_LINK
        when (scanned) {
            is ScannedText.Totp -> {
                sink(ScanState.Importing)
                importForCheck(scanned.source, domain = null) { e ->
                    if (e.toList) {
                        sink(null)
                        _error.value = e
                    } else {
                        sink(ScanState.Message(e.text))
                    }
                }
            }
            is ScannedText.Migration -> collectPart(scanned.part, channel, sink)
            ScannedText.Hotp -> sink(ScanState.Message(R.string.hotp_unsupported))
            ScannedText.InvalidTotp -> sink(ScanState.Message(if (link) R.string.link_invalid_code else R.string.qr_invalid_code))
            ScannedText.NotTotp -> sink(ScanState.Message(if (link) R.string.link_invalid_code else R.string.qr_not_totp))
        }
    }

    /**
     * One export part from the camera, one picture or a link (import-confirmation §4.3): collected in memory, no key
     * is created. A complete collection goes to the import screen once its StrongBox states are known
     * ([confirmWhenKnown]); otherwise [sink] shows the progress or the duplicate. The reminder comes from the
     * collection's channels, so a part from a picture keeps the red card for the whole export.
     */
    private fun collectPart(part: MigrationPart, channel: TotpChannel, sink: (ScanState?) -> Unit) {
        val r = ExportCollection.collect(collection, part, channel, ::newCollectionId)
        collection = r.collection
        logCollect(part, r)
        val c = r.collection
        if (c.complete) {
            val started = generation
            viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) { confirmWhenKnown(c, sink, 0, 0, started) }
        } else {
            val reminder = ImportFlow.reminder(c.channels)
            sink(
                when (r) {
                    is Collect.Added -> ScanState.Collected(c.done, c.size, reminder)
                    is Collect.Duplicate -> ScanState.Duplicate(c.done, c.size, reminder)
                },
            )
        }
    }

    /** The log lines of one collected part (import-confirmation §11): counts and part numbers only. */
    private fun logCollect(part: MigrationPart, r: Collect) {
        val n = part.batchSize
        when (r) {
            is Collect.Added -> {
                if (r.replaced) Log.i(TAG, "TOTP: export replaced by another export")
                Log.i(TAG, "TOTP: export part ${part.batchIndex + 1}/$n collected (${r.collection.done}/$n)")
            }
            is Collect.Duplicate -> Log.i(TAG, "TOTP: export part ${part.batchIndex + 1}/$n already collected")
        }
    }

    /**
     * The import screen of the complete collection [c] once the StrongBox states of its kinds are known
     * (import-confirmation T7, §4.3; strongbox-self-test R6.2 for the whole export): at once when they are known,
     * else after `WaitingForStrongBox` in [sink]. A probe that ends with a state still *unknown* zeroes the
     * collection and shows `export_strongbox_unfinished` (R4.3). Whoever moved the generation or replaced the
     * collection meanwhile has zeroed it (T6), so a stale wait shows nothing.
     */
    private suspend fun confirmWhenKnown(
        c: ExportCollection,
        sink: (ScanState?) -> Unit,
        skippedSingle: Int,
        skippedOther: Int,
        started: Int,
    ) {
        if (capabilities.statesKnown(c.kinds)) {
            showConfirm(c, skippedSingle, skippedOther)
            return
        }
        _busy.value = true
        sink(ScanState.WaitingForStrongBox)
        Log.i(TAG, "TOTP: export waits for the StrongBox probe")
        val known = try {
            capabilities.awaitKnown(c.kinds, probeRunning)
        } catch (e: CancellationException) {
            c.destroy()
            if (collection === c) collection = null
            throw e
        }
        when {
            CheckFlow.isStale(started, generation) || collection !== c -> return
            !known -> {
                val reminder = ImportFlow.reminder(c.channels)
                dropCollection("probe unfinished")
                _busy.value = false
                sink(ScanState.Message(R.string.export_strongbox_unfinished, reminder))
            }
            else -> showConfirm(c, skippedSingle, skippedOther)
        }
    }

    /** The import screen for [c] (import-confirmation M1, §4.3). */
    private fun showConfirm(c: ExportCollection, skippedSingle: Int, skippedOther: Int) {
        _busy.value = false
        _scan.value = null
        _received.value = null
        val confirm = ImportFlow.confirm(c, skippedSingle, skippedOther)
        _importState.value = confirm
        Log.i(TAG, "TOTP: export complete: ${confirm.toImport.size} to import, ${confirm.ignored.size} not imported")
    }

    /**
     * Pictures from the photo picker (`GALLERY`) or a share (`SHARED_IMAGE`) (§7.7, T34): first [changeAddScreen],
     * then none, too many, one picture (handled as one camera scan) or several (taken as an export,
     * strictly one picture at a time). A URI that fails [acceptsShareUri] is never opened. The URIs and
     * the decoded texts are never logged.
     */
    fun receivePictures(uris: List<Uri>, channel: TotpChannel) {
        changeAddScreen()
        Log.i(TAG, "Receive: ${uris.size} pictures (${channel.name})")
        val sink: (ScanState?) -> Unit = { _received.value = it?.let { s -> Received(channel, s) } }
        when (pictureCount(uris.size)) {
            PictureCount.NONE -> sink(ScanState.Message(R.string.received_nothing))
            PictureCount.TOO_MANY -> sink(ScanState.TooMany(MAX_PICTURES))
            PictureCount.ONE -> receiveOne(uris[0], channel, sink)
            PictureCount.SEVERAL -> receiveSeveral(uris, channel, sink)
        }
    }

    /** One picture (§7.7): its text goes through [dispatch], as one camera scan. */
    private fun receiveOne(uri: Uri, channel: TotpChannel, sink: (ScanState?) -> Unit) {
        val started = generation
        sink(ScanState.Importing)
        viewModelScope.launch {
            val picture = readAccepted(uri)
            if (CheckFlow.isStale(started, generation)) {
                Log.i(TAG, "Receive: left; the picture's result is not shown")
                return@launch
            }
            when (picture) {
                is PictureText.Text -> dispatch(picture.text, channel, sink)
                PictureText.NoQr -> sink(ScanState.Message(R.string.picture_no_qr))
                PictureText.Unreadable -> sink(ScanState.Message(R.string.picture_unreadable))
            }
        }
    }

    /**
     * Several pictures (§7.7, T34; import-confirmation T8, §4.4): one at a time, in the order received; each export
     * part is collected ([ExportCollection.collect]), no key is created. A single code's secret is destroyed at
     * once and the picture counted as skipped. Before each picture, after each read (before anything is parsed)
     * and before anything is shown, a stale generation stops the loop and shows nothing. At the end [severalEnd]
     * decides by the current collection: the import screen, its progress, or the skip lines.
     */
    private fun receiveSeveral(uris: List<Uri>, channel: TotpChannel, sink: (ScanState?) -> Unit) {
        val started = generation
        sink(ScanState.Importing)
        viewModelScope.launch {
            val outcomes = mutableListOf<PictureOutcome>()
            for ((i, uri) in uris.withIndex()) {
                if (CheckFlow.isStale(started, generation)) {
                    Log.i(TAG, "Receive: left; ${uris.size - i} pictures not read")
                    return@launch
                }
                val picture = readAccepted(uri)
                // Before ScannedText.classify, so no TotpSecret exists yet (import-confirmation §4.4).
                if (CheckFlow.isStale(started, generation)) {
                    Log.i(TAG, "Receive: left; ${uris.size - i} pictures not read")
                    return@launch
                }
                val outcome = if (picture !is PictureText.Text) {
                    PictureOutcome.OTHER
                } else {
                    when (val scanned = ScannedText.classify(picture.text, channel)) {
                        is ScannedText.Totp -> {
                            scanned.source.secret.destroy()
                            PictureOutcome.SINGLE_CODE
                        }
                        is ScannedText.Migration -> {
                            val r = ExportCollection.collect(collection, scanned.part, channel, ::newCollectionId)
                            collection = r.collection
                            logCollect(scanned.part, r)
                            if (r is Collect.Added) PictureOutcome.COLLECTED else PictureOutcome.OTHER
                        }
                        ScannedText.Hotp, ScannedText.InvalidTotp, ScannedText.NotTotp -> PictureOutcome.OTHER
                    }
                }
                outcomes += outcome
            }
            if (CheckFlow.isStale(started, generation)) {
                Log.i(TAG, "Receive: left; 0 pictures not read")
                return@launch
            }
            val c = collection
            val progress = c?.let { Progress(it.done, it.size, ImportFlow.reminder(it.channels)) }
            when (val end = severalEnd(progress, outcomes)) {
                is SeveralEnd.Confirm -> confirmWhenKnown(c!!, sink, end.skippedSingle, end.skippedOther, started)
                is SeveralEnd.Show -> sink(end.state)
            }
        }
    }

    /** Reads [uri] with [readPicture], or gives `Unreadable` without opening it when it fails [acceptsShareUri]. */
    private suspend fun readAccepted(uri: Uri): PictureText {
        if (!acceptsShareUri(uri.scheme, uri.authority, ownPackage)) {
            Log.i(TAG, "Receive: picture URI refused")
            return PictureText.Unreadable
        }
        return readPicture(uri)
    }

    /**
     * An `otpauth://` or `otpauth-migration://` link (§7.7, T33): first [changeAddScreen], then through [dispatch]
     * with the channel `SHARED_LINK`, as one camera scan; a link that fails [acceptsLink] is
     * `link_invalid_code`. The link is never logged or kept.
     */
    fun receiveLink(text: String) {
        changeAddScreen()
        Log.i(TAG, "Receive: link")
        val sink: (ScanState?) -> Unit = { _received.value = it?.let { s -> Received(TotpChannel.SHARED_LINK, s) } }
        if (acceptsLink(text)) dispatch(text, TotpChannel.SHARED_LINK, sink)
        else sink(ScanState.Message(R.string.link_invalid_code))
    }

    /** *Scan again* / *Scan next code*: the camera screen scans with a fresh analyzer. */
    fun scanAgain() {
        val s = _scan.value
        if (s is ScanState.Importing || s is ScanState.WaitingForStrongBox) return
        _scan.value = null
    }

    /** What `MainActivity` prompts for: the shown export's id and count, or null (import-confirmation T2). */
    fun importPrompt(): ImportPrompt? = ImportFlow.promptRequest(_importState.value, _busy.value)

    /**
     * The import prompt succeeded with [confirmed] (import-confirmation T2, T4, T11, §4.5): only while it is for the
     * shown collection. The view model gives the collection up first (I4), then the importer creates the keys
     * in a job entered at once, whose `finally` zeroes every secret. Leaving during the import does not undo it.
     */
    fun importConfirmed(confirmed: UserConfirmed) {
        if (!ImportFlow.accepts(_importState.value, collection?.id, confirmed.credentialId)) {
            Log.i(TAG, "TOTP: export confirmation no longer applies")
            return
        }
        val c = collection!!
        collection = null
        val reminder = ImportFlow.reminder(c.channels)
        val count = c.importable.size
        _importState.value = ImportState.Importing(count, reminder)
        _busy.value = true
        val started = generation
        Log.i(TAG, "TOTP: export confirmed; importing $count codes")
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            val report = try {
                importer.importConfirmed(c, confirmed)
            } catch (e: CancellationException) {
                throw e                                         // the importer zeroed everything
            } catch (e: Exception) {
                // The importer logs a TotpKeyException's cause itself.
                if (e !is TotpKeyException) Log.e(TAG, "TOTP: export import failed (${e.javaClass.simpleName})")
                if (!CheckFlow.isStale(started, generation)) {
                    _busy.value = false
                    _importState.value = null
                    _error.value = if (e is TotpKeyException && e.reason == TotpKeyException.Reason.WELCOME_NOT_ACCEPTED) {
                        importError(e.reason)
                    } else {
                        AddError(R.string.code_error_import, toList = true)
                    }
                }
                return@launch
            }
            if (CheckFlow.isStale(started, generation)) {
                Log.i(TAG, "TOTP: export import finished after the user left; no report")
                return@launch
            }
            _busy.value = false
            _importState.value = ImportState.Done(report.saved, report.failed, reminder)
        }
    }

    /**
     * The import prompt for [id] was cancelled or failed (import-confirmation R1.7): nothing is imported, the
     * collection is zeroed, and the list says so. Ignored when the import screen shows something else by now.
     */
    fun importPromptFailed(id: String) {
        val s = _importState.value
        if (s !is ImportState.Confirm || s.id != id) return
        leave()
        _error.value = AddError(R.string.import_cancelled, toList = true)
    }

    private fun importError(reason: TotpKeyException.Reason) = when (reason) {
        TotpKeyException.Reason.SOFTWARE -> AddError(R.string.code_error_software, toList = false)
        TotpKeyException.Reason.WELCOME_NOT_ACCEPTED -> AddError(R.string.code_error_internal, toList = true)
        else -> AddError(R.string.code_error_import, toList = false)
    }

    /** The alias of the pending entry's key, or null without a pending entry (strongbox-self-test §6.2). */
    fun checkAlias(): String? = _pending.value?.alias

    /** The automatic prompt starts (one per key, §7.6); a rotation does not repeat it. */
    fun autoPromptStarted() {
        _check.value = _check.value?.let(CheckFlow::autoPromptStarted)
    }

    /**
     * The check prompt for [alias] succeeded with [mac] (T7): reads the wall clock now and, while the
     * entry holds its secret, runs the self-test (strongbox-self-test §6.3, §7.2): `Passed` shows its
     * code, `RetryOnTee` prompts again for the TEE key, `Refused` shows `code_error_selftest` and leaves.
     * Once the secret is gone (*Show new code*), the code is computed from [mac] alone and the HMAC output
     * zeroed. Returns true when a code shows on the check screen; false when the result no longer
     * applies (the user left during the prompt) or no code could be computed. Main thread.
     */
    suspend fun codeShown(alias: String, startedGeneration: Int, mac: Mac): Boolean {
        val p = _pending.value ?: return false
        if (CheckFlow.isStale(startedGeneration, generation) || checkAlias() != alias) return false
        val now = wallClock()
        val step = timeStep(now, p.periodSeconds)
        val code = try {
            if (p.secretHeld) {
                when (val result = importer.selfTest(p, mac, step)) {
                    is SelfTest.Passed -> result.code
                    SelfTest.RetryOnTee -> {
                        if (!CheckFlow.isStale(startedGeneration, generation) && _pending.value === p) {
                            _check.value = _check.value?.let(CheckFlow::retryOnTee)
                        }
                        return false
                    }
                    SelfTest.Refused -> {
                        if (!CheckFlow.isStale(startedGeneration, generation) && _pending.value === p) {
                            _error.value = AddError(R.string.code_error_selftest, toList = true)
                            leave()
                        }
                        return false
                    }
                }
            } else {
                withContext(Dispatchers.IO) {
                    val hmac = mac.doFinal(counterBytes(step))
                    try {
                        truncate(hmac, p.digits)
                    } finally {
                        hmac.fill(0)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "TOTP: check code for ${p.id.take(8)} failed (${e.javaClass.simpleName})")
            promptFailed()
            return false
        }
        if (CheckFlow.isStale(startedGeneration, generation) || checkAlias() != alias) return false
        val shown = ShownCode(code, expiresAt(step, p.periodSeconds), p.periodSeconds * 1000L)
        _check.value = _check.value?.let { CheckFlow.promptSucceeded(it, shown, now) }
        return true
    }

    /** The check prompt was cancelled or failed: *Show code*. */
    fun promptFailed() {
        _check.value = _check.value?.let(CheckFlow::promptFailed)
    }

    /** The check code [code] expired: *Show new code* (R4.6). Ignored when another code shows by now. */
    fun codeExpired(code: ShownCode) {
        val s = _check.value ?: return
        if (s.code === code) _check.value = CheckFlow.codeExpired(s)
    }

    /** The check key vanished before its prompt (§13): the message, then the key goes and the list shows. */
    fun checkKeyMissing() {
        _error.value = AddError(R.string.code_error_import, toList = true)
        leave()
    }

    /**
     * *Confirm* (strongbox-self-test M13): saves the entry with its one key. A failed save shows
     * `code_error_save` and keeps the check screen with its key (§13).
     */
    fun confirm() {
        val s = _check.value ?: return
        val p = _pending.value ?: return
        if (_busy.value) return
        val outcome = CheckFlow.confirmed(s) ?: return
        val started = generation
        _busy.value = true
        saving = true
        viewModelScope.launch {
            try {
                importer.save(p, outcome.lastShownAt)
            } catch (e: CancellationException) {
                saving = false
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "TOTP: saving ${p.id.take(8)} failed (${e.javaClass.simpleName})")
                saving = false
                if (CheckFlow.isStale(started, generation)) {
                    importer.discard(p)                         // the user left during the save
                } else {
                    _busy.value = false
                    _error.value = AddError(R.string.code_error_save, toList = false)
                }
                return@launch
            }
            saving = false
            if (!CheckFlow.isStale(started, generation)) _busy.value = false
            if (_pending.value === p) {
                _pending.value = null
                _check.value = null
            }
            // A code from a picture: the reminder to delete the picture comes after the save (M42), with
            // the icon offer of an image address or a domain-like issuer (M48).
            showAfterSave(
                p.id,
                reminder(p.channel, exportRead = false, codeRead = true),
                iconOffer(p.id, p.imageUrl, p.issuer, p.domain),
            )
            _saved.value = p.id                                 // after the dialog's state (talkback-focus-after-prompt T3)
            onSaved(p)
        }
    }

    /** *Cancel* (strongbox-self-test M13, R8.2): the key goes, nothing is saved. Ignored while a save runs. */
    fun cancel() {
        if (_busy.value) return
        if (CheckFlow.cancelled() == CheckOutcome.Discard) leave()
    }

    /**
     * KeltKey went to the background (not a configuration change): an entry that still holds its secret
     * is discarded unless a prompt runs, since the screen-lock prompt is an activity of its own
     * (strongbox-self-test R3.2, T9). Once a code was shown, the check screen stays (R8.4).
     */
    fun backgrounded(promptRunning: Boolean) {
        val p = _pending.value ?: return
        if (!p.secretHeld || promptRunning) return
        Log.i(TAG, "TOTP: background with the secret of ${p.id.take(8)} held; discarding it")
        leave()
    }

    /**
     * Switching between the add screens (*Use camera instead*, *Use text instead*, *Scan next code*, a new
     * picture pick, share or link; import-confirmation T6, §4.2): a running import or picture loop becomes stale
     * (it is not cancelled), a pending entry is discarded with its secret, the results and the import screen
     * are cleared, and the secret field is cleared. An incomplete collection stays; a complete one is zeroed,
     * because it leaves memory through the import screen only (R3.7).
     */
    fun changeAddScreen() {
        generation++
        _busy.value = false
        _scan.value = null
        _received.value = null
        _importState.value = null
        secretText = ""
        if (collection?.complete == true) dropCollection("screen changed")
        val p = _pending.value
        _pending.value = null
        _check.value = null
        // A running save is not undone: it keeps its key, or discards it itself if it fails.
        if (p != null && !saving) viewModelScope.launch { importer.discard(p) }
    }

    /**
     * Back to the Codes list from an add, check, result or import screen (§7.1, §7.3; import-confirmation T6,
     * §4.2): as [changeAddScreen], and any collection is zeroed.
     */
    fun leave() {
        dropCollection("left")
        changeAddScreen()
    }

    /** Zeroes and forgets the collection, if any (import-confirmation I3). */
    private fun dropCollection(why: String) {
        val c = collection ?: return
        c.destroy()
        collection = null
        Log.i(TAG, "TOTP: export discarded ($why)")
    }

    /** A collection never outlives its view model with its secrets intact (import-confirmation I3). */
    override fun onCleared() {
        dropCollection("cleared")
    }

    private companion object {
        const val TAG = "KeltKey"
    }
}

/**
 * The state after a scan (§7.3), or after received pictures or a link (§7.7). The camera passes the
 * defaults of [Reminder], `skippedSingle` and `skippedOther` and never produces [TooMany].
 */
sealed interface ScanState {
    /** An import runs: the progress indicator. */
    data object Importing : ScanState

    /** A complete export waits for the StrongBox probe (import-confirmation T7): progress and `export_waiting_strongbox`. */
    data object WaitingForStrongBox : ScanState

    /** A message ([text]) with *Scan again*: HOTP, not a TOTP code, an unusable code, a failed import. */
    class Message(@param:StringRes val text: Int, val reminder: Reminder = Reminder.NONE) : ScanState

    /**
     * Parts of an export are collected and some are missing (import-confirmation T5, §5.3): [done] of [size] parts;
     * for several pictures also the pictures skipped with a single code ([skippedSingle]) or for any other
     * reason ([skippedOther]). Nothing is imported yet.
     */
    class Collected(
        val done: Int,
        /** 64-bit on purpose, as read from the export (see `MigrationPart`). */
        val size: Long,
        val reminder: Reminder = Reminder.NONE,
        val skippedSingle: Int = 0,
        val skippedOther: Int = 0,
    ) : ScanState

    /** Several pictures without any export part and no collection (import-confirmation T8): the skip lines. */
    class Skipped(val skippedSingle: Int, val skippedOther: Int) : ScanState

    /** A part of the collection that was already read (import-confirmation R3.3): nothing is collected again. */
    class Duplicate(val done: Int, val size: Long, val reminder: Reminder = Reminder.NONE) : ScanState

    /** More than [max] pictures were received: none is read. */
    class TooMany(val max: Int) : ScanState
}

/** What received pictures or a link gave (§7.7): their [channel] and the result screen's [state]. */
class Received(val channel: TotpChannel, val state: ScanState)

/** The shown name of a pending entry: its default name (T25), or [unnamed]. */
fun pendingName(p: PendingEntry, unnamed: String): String = EntryText.defaultCodeName(p.issuer, p.userName).ifBlank { unnamed }
