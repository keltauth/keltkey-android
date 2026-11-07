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
import app.keltkey.keystore.KeyKind
import app.keltkey.keystore.of
import app.keltkey.totp.EntryText
import app.keltkey.totp.ImportReport
import app.keltkey.totp.MigrationEntry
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
 * A message of the add and check screens (totp-codes §13). [toList] leaves the add screens for the
 * Codes list (the Welcome gate refused, or the check key vanished).
 */
class AddError(@param:StringRes val text: Int, val toList: Boolean)

/**
 * Adding a code (totp-codes §7; strongbox-self-test §7): the import of a scanned, typed or linked entry,
 * the pending entry between its import and its save, its self-test after the first prompt, the check
 * screen's [CheckFlow] state (totp-codes T12), and the wait of an export part for the StrongBox probe
 * (strongbox-self-test T11). Activity-scoped:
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
    /** The StrongBox states an export part waits for (strongbox-self-test §7.4). */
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
     * The entry between its import and its save; the check screen shows only while it is set and not
     * [PendingEntry.direct] (§7.1; strongbox-self-test §7.3).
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
     * The export batch being collected (§7.3): a plain field, not saved state. Leaving the camera
     * screen, the background and a stale result keep it; *Done* and a part of another batch end it.
     */
    private var batch: Batch? = null

    /** A save is running; [leave] then leaves its key to it. Main thread. */
    private var saving = false

    /**
     * The export part waiting for the StrongBox probe (strongbox-self-test T11), or null; [leave]
     * destroys its secrets at once. Main thread.
     */
    private var waiting: MigrationPart? = null

    private val _openAfterSave = MutableStateFlow<OpenAfterSave?>(null)

    /**
     * A code saved straight from a link (strongbox-self-test M14, T12), whose row opens on the Codes
     * list with the code from its self-test; [openedAfterSave] clears it once the row is open.
     */
    val openAfterSave: StateFlow<OpenAfterSave?> = _openAfterSave.asStateFlow()

    private val _afterSave = MutableStateFlow<AfterSave?>(null)

    /**
     * The dialog after a code was saved (M42, M48): the delete-the-picture reminder and the icon offer.
     * It stays until [afterSaveAnswered], across app switches and rotations; never saved state.
     */
    val afterSave: StateFlow<AfterSave?> = _afterSave.asStateFlow()

    fun openedAfterSave() {
        _openAfterSave.value = null
    }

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

    private fun showAfterSave(id: String, reminder: Reminder, offer: IconOffer?, backup: Boolean = false) {
        if (backup || reminder != Reminder.NONE || offer != null) _afterSave.value = AfterSave(id, reminder, offer, backup)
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
        importForCheck(source, domain, direct = false) { _error.value = it }
        secretText = ""
    }

    /**
     * Imports a scanned, typed or ([direct]) linked [source] in a job of its own (§7.3); a result of an
     * older [generation] is discarded. A direct entry keeps the result screen at `Importing` while its
     * prompt runs (strongbox-self-test §7.3). [onFailed] gets the message of a failure that still applies.
     */
    private fun importForCheck(source: TotpSource, domain: String?, direct: Boolean, onFailed: (AddError) -> Unit) {
        val started = generation
        _busy.value = true
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            val result = try {
                importer.importForCheck(source, domain, direct)
            } catch (e: TotpKeyException) {
                // TotpKeyStore and TotpImporter logged the cause.
                if (!CheckFlow.isStale(started, generation)) {
                    _busy.value = false
                    onFailed(importError(e.reason))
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
            if (!direct) _received.value = null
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
     * [ScannedText.classify]: a TOTP code goes to the check screen, or from a link straight to its prompt
     * (strongbox-self-test M14), an export part is imported once its StrongBox states are known (T9;
     * strongbox-self-test M12), anything else is a message. [sink] is the screen state it writes: the camera's [scan], or
     * [received] for pictures and links. The text is never logged or kept.
     */
    private fun dispatch(text: String, channel: TotpChannel, sink: (ScanState?) -> Unit) {
        val scanned = ScannedText.classify(text, channel)
        Log.i(TAG, "TOTP: scanned ${scanned.javaClass.simpleName}")
        val link = channel == TotpChannel.SHARED_LINK
        when (scanned) {
            is ScannedText.Totp -> {
                sink(ScanState.Importing)
                importForCheck(scanned.source, domain = null, direct = link) { e ->
                    if (e.toList) {
                        sink(null)
                        _error.value = e
                    } else {
                        sink(ScanState.Message(e.text))
                    }
                }
            }
            is ScannedText.Migration ->
                importPart(scanned.part, channel, sink, reminder(channel, exportRead = true, codeRead = false))
            ScannedText.Hotp -> sink(ScanState.Message(R.string.hotp_unsupported))
            ScannedText.InvalidTotp -> sink(ScanState.Message(if (link) R.string.link_invalid_code else R.string.qr_invalid_code))
            ScannedText.NotTotp -> sink(ScanState.Message(if (link) R.string.link_invalid_code else R.string.qr_not_totp))
        }
    }

    /**
     * One QR code of an export (§7.3, T9), with the batch rules: imported and saved by the StrongBox
     * states (strongbox-self-test M12); a part of the tracked batch that is already done destroys its
     * secrets and imports nothing; a part of another batch replaces the tracked one. The tracked batch
     * lives until *Done*, another batch, or the end of the process. A part that is not
     * [MigrationPart.isTrackable] ends any tracked batch and is imported without being tracked.
     *
     * While an algorithm of the part is *unknown*, the part waits in [waiting] for the probe, with
     * `WaitingForStrongBox` in [sink] (strongbox-self-test §7.4, T11): [leave] makes it [PartResult.Stale];
     * a probe that ends without the states makes it [PartResult.StrongBoxUnfinished] with its secrets
     * destroyed. Either unmarks the part, so it can be scanned again. Never reads or writes
     * [generation], [busy], [scan], [received] or [error]; [sink] is its only screen state.
     */
    private suspend fun importPartAwait(part: MigrationPart, channel: TotpChannel, sink: (ScanState?) -> Unit): PartResult {
        val tracked = when {
            !part.isTrackable -> Batch(part.batchId, part.batchSize).also { batch = null }
            else -> batch?.takeIf { it.id == part.batchId && it.size == part.batchSize }
                ?: Batch(part.batchId, part.batchSize).also { batch = it }
        }
        if (part.batchIndex in tracked.done) {
            part.entries.forEach { it.secret?.destroy() }
            return PartResult.Duplicate(tracked.done.size, tracked.size)
        }
        // Marked at once, so a rescan of this part while it imports (after leaving and returning) is a
        // duplicate; a failed import unmarks it.
        tracked.done += part.batchIndex
        val kinds = part.entries.filter { it.kind == MigrationEntry.Kind.TOTP }.map { KeyKind.of(it.algorithm) }.toSet()
        if (!capabilities.statesKnown(kinds)) {
            Log.i(TAG, "TOTP: export part ${part.batchIndex + 1}/${part.batchSize} waits for the StrongBox probe")
            sink(ScanState.WaitingForStrongBox)
            waiting = part
            val known = try {
                capabilities.awaitKnown(kinds, probeRunning)
            } catch (e: CancellationException) {
                if (waiting === part) waiting = null
                part.entries.forEach { it.secret?.destroy() }
                tracked.done -= part.batchIndex
                throw e
            }
            if (waiting !== part) {
                // leave() destroyed the secrets already.
                part.entries.forEach { it.secret?.destroy() }
                tracked.done -= part.batchIndex
                return PartResult.Stale
            }
            waiting = null
            if (!known) {
                Log.i(TAG, "TOTP: StrongBox probe ended without a result; export part ${part.batchIndex + 1}/${part.batchSize} not imported")
                part.entries.forEach { it.secret?.destroy() }
                tracked.done -= part.batchIndex
                return PartResult.StrongBoxUnfinished
            }
            sink(ScanState.Importing)
        }
        val report = try {
            importer.importExported(part, channel)
        } catch (e: TotpKeyException) {
            tracked.done -= part.batchIndex
            return PartResult.Failed(e.reason)                  // TotpKeyStore and TotpImporter logged the cause
        } catch (e: CancellationException) {
            tracked.done -= part.batchIndex
            throw e
        } catch (e: Exception) {
            tracked.done -= part.batchIndex
            Log.e(TAG, "TOTP: export import failed (${e.javaClass.simpleName})")
            return PartResult.Failed(null)
        }
        return PartResult.Imported(report, tracked.done.size, tracked.size)
    }

    /**
     * One export part with its screen state (§7.3, §7.7): the progress indicator in [sink], then in a
     * job of its own the part's report, a duplicate or a message, each with [reminder]. A stale result
     * keeps its saved entries and shows no report.
     */
    private fun importPart(part: MigrationPart, channel: TotpChannel, sink: (ScanState?) -> Unit, reminder: Reminder) {
        val started = generation
        _busy.value = true
        sink(ScanState.Importing)
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            val result = importPartAwait(part, channel, sink)
            if (result is PartResult.Stale) return@launch
            if (CheckFlow.isStale(started, generation)) {
                Log.i(TAG, "TOTP: export part finished after the user left; no report")
                return@launch
            }
            _busy.value = false
            when (result) {
                is PartResult.Imported -> sink(
                    ScanState.Report(result.report.saved, result.report.hotp, result.report.invalid, result.done, result.size, reminder),
                )
                is PartResult.Duplicate -> sink(ScanState.Duplicate(result.done, result.size, reminder))
                PartResult.StrongBoxUnfinished -> sink(ScanState.Message(R.string.export_strongbox_unfinished, reminder))
                PartResult.Stale -> Unit
                is PartResult.Failed -> if (result.reason == TotpKeyException.Reason.WELCOME_NOT_ACCEPTED) {
                    sink(null)
                    _error.value = importError(result.reason)
                } else {
                    sink(ScanState.Message(R.string.code_error_import, reminder))
                }
            }
        }
    }

    /**
     * Pictures from the photo picker (`GALLERY`) or a share (`SHARED_IMAGE`) (§7.7, T34): first [leave],
     * then none, too many, one picture (handled as one camera scan) or several (taken as an export,
     * strictly one picture at a time). A URI that fails [acceptsShareUri] is never opened. The URIs and
     * the decoded texts are never logged.
     */
    fun receivePictures(uris: List<Uri>, channel: TotpChannel) {
        leave()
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
     * Several pictures (§7.7, T9, T34): one at a time, in the order received; each export part is
     * imported and saved through [importPartAwait] before the next picture is read. A single code's
     * secret is destroyed at once and the picture counted as skipped. Before each picture and before
     * anything is shown, a stale generation stops the loop and shows nothing; entries already saved
     * stay in every case.
     */
    private fun receiveSeveral(uris: List<Uri>, channel: TotpChannel, sink: (ScanState?) -> Unit) {
        val started = generation
        sink(ScanState.Importing)
        viewModelScope.launch {
            val reports = mutableListOf<ImportReport>()
            val outcomes = mutableListOf<PictureOutcome>()
            var exportRead = false
            for ((i, uri) in uris.withIndex()) {
                if (CheckFlow.isStale(started, generation)) {
                    Log.i(TAG, "Receive: left; ${uris.size - i} pictures not read")
                    return@launch
                }
                val picture = readAccepted(uri)
                val outcome = if (picture !is PictureText.Text) {
                    PictureOutcome.OTHER
                } else {
                    when (val scanned = ScannedText.classify(picture.text, channel)) {
                        is ScannedText.Totp -> {
                            scanned.source.secret.destroy()
                            PictureOutcome.SINGLE_CODE
                        }
                        is ScannedText.Migration -> {
                            exportRead = true
                            when (val result = importPartAwait(scanned.part, channel, sink)) {
                                is PartResult.Imported -> {
                                    reports += result.report
                                    PictureOutcome.IMPORTED
                                }
                                is PartResult.Duplicate -> PictureOutcome.OTHER
                                PartResult.Stale -> return@launch
                                PartResult.StrongBoxUnfinished -> {
                                    if (!CheckFlow.isStale(started, generation)) {
                                        sink(
                                            ScanState.Message(
                                                R.string.export_strongbox_unfinished,
                                                reminder(channel, exportRead = true, codeRead = false),
                                            ),
                                        )
                                    }
                                    return@launch
                                }
                                is PartResult.Failed -> {
                                    if (CheckFlow.isStale(started, generation)) {
                                        Log.i(TAG, "Receive: left; ${uris.size - i - 1} pictures not read")
                                    } else if (result.reason == TotpKeyException.Reason.WELCOME_NOT_ACCEPTED) {
                                        _received.value = null
                                        _error.value = importError(result.reason)
                                    } else {
                                        sink(ScanState.Message(R.string.code_error_import, reminder(channel, exportRead = true, codeRead = false)))
                                    }
                                    return@launch
                                }
                            }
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
            val tracked = batch
            sink(
                severalReport(
                    reports,
                    outcomes,
                    tracked?.done?.size ?: 0,
                    tracked?.size ?: 0,
                    reminder(channel, exportRead, codeRead = false),
                ),
            )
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
     * An `otpauth://` or `otpauth-migration://` link (§7.7, T33): first [leave], then through [dispatch]
     * with the channel `SHARED_LINK`, as one camera scan; a link that fails [acceptsLink] is
     * `link_invalid_code`. The link is never logged or kept.
     */
    fun receiveLink(text: String) {
        leave()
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

    /** *Done* after the last part of an export: the batch is complete and no longer tracked. */
    fun batchDone() {
        batch = null
        leave()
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
     * zeroed. A link code is saved after `Passed` and opens on the list ([saveDirect]). Returns true when
     * a code shows on the check screen; false when the result no longer applies (the user left during the
     * prompt), no code could be computed, or the code shows elsewhere. Main thread.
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
        if (p.direct) {
            saveDirect(p, shown, now)
            return false
        }
        _check.value = _check.value?.let { CheckFlow.promptSucceeded(it, shown, now) }
        return true
    }

    /**
     * A link code passed its self-test (strongbox-self-test M14, §7.3): saved at once with [shownAt] as
     * its last use, then the Codes list opens its row with [shown] ([openAfterSave]) under the after-save
     * dialog. A failed save deletes the key and shows `code_error_save` on the result screen.
     */
    private suspend fun saveDirect(p: PendingEntry, shown: ShownCode, shownAt: Long) {
        val started = generation
        saving = true
        try {
            importer.save(p, shownAt)
        } catch (e: CancellationException) {
            saving = false
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "TOTP: saving ${p.id.take(8)} failed (${e.javaClass.simpleName})")
            saving = false
            if (CheckFlow.isStale(started, generation)) {
                importer.discard(p)                             // the user left during the save
            } else {
                leave()
                _received.value = Received(TotpChannel.SHARED_LINK, ScanState.Message(R.string.code_error_save))
            }
            return
        }
        saving = false
        if (CheckFlow.isStale(started, generation)) return     // saved; the user went elsewhere
        _pending.value = null
        _check.value = null
        _received.value = null
        _openAfterSave.value = OpenAfterSave(p.id, shown)
        // A link had no check screen, so the backup reminder comes after the save (totp-codes M49).
        showAfterSave(p.id, Reminder.NONE, iconOffer(p.id, p.imageUrl, p.issuer, domain = null), backup = true)
    }

    /**
     * The check prompt was cancelled or failed: *Show code*. For a link code nothing is saved: the entry
     * is discarded and the result screen says so (strongbox-self-test R9.3).
     */
    fun promptFailed() {
        if (_pending.value?.direct == true) {
            leave()
            _received.value = Received(TotpChannel.SHARED_LINK, ScanState.Message(R.string.link_not_saved))
            return
        }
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
     * Back on an add, check or result screen (§7.1, §7.3): a running import or picture loop becomes
     * stale (it is not cancelled), a pending entry is discarded with its secret, a waiting export part's
     * secrets are destroyed (strongbox-self-test T11), the result is cleared, and the secret field is
     * cleared.
     */
    fun leave() {
        generation++
        _busy.value = false
        _scan.value = null
        _received.value = null
        secretText = ""
        waiting?.entries?.forEach { it.secret?.destroy() }
        waiting = null
        val p = _pending.value
        _pending.value = null
        _check.value = null
        // A running save is not undone: it keeps its key, or discards it itself if it fails.
        if (p != null && !saving) viewModelScope.launch { importer.discard(p) }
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

    /** An export part waits for the StrongBox probe (strongbox-self-test §7.4): progress and `export_waiting_strongbox`. */
    data object WaitingForStrongBox : ScanState

    /** A message ([text]) with *Scan again*: HOTP, not a TOTP code, an unusable code, a failed import. */
    class Message(@param:StringRes val text: Int, val reminder: Reminder = Reminder.NONE) : ScanState

    /**
     * An export part was imported: the counts, and the batch's progress ([done] of [size] parts). For
     * several pictures also the pictures skipped with a single code ([skippedSingle]) or for any other
     * reason ([skippedOther]).
     */
    class Report(
        val saved: Int,
        val hotp: Int,
        val invalid: Int,
        val done: Int,
        val size: Int,
        val reminder: Reminder = Reminder.NONE,
        val skippedSingle: Int = 0,
        val skippedOther: Int = 0,
    ) : ScanState {
        val complete: Boolean get() = done >= size
    }

    /** A part of the tracked batch that was already imported: nothing is imported again. */
    class Duplicate(val done: Int, val size: Int, val reminder: Reminder = Reminder.NONE) : ScanState

    /** More than [max] pictures were received: none is read. */
    class TooMany(val max: Int) : ScanState
}

/** What received pictures or a link gave (§7.7): their [channel] and the result screen's [state]. */
class Received(val channel: TotpChannel, val state: ScanState)

/** The outcome of one export part's import, without any screen state (§7.7). */
private sealed interface PartResult {
    /** Imported: its report, and [done] of [size] parts of its batch, as §7.3's report shows them. */
    class Imported(val report: ImportReport, val done: Int, val size: Int) : PartResult

    /** A part of the tracked batch that was already imported. */
    class Duplicate(val done: Int, val size: Int) : PartResult

    /** The import failed: a [TotpKeyException]'s reason, or null for any other exception. */
    class Failed(val reason: TotpKeyException.Reason?) : PartResult

    /** The probe ended while an algorithm of the part was still *unknown*: nothing imported (R6.3). */
    data object StrongBoxUnfinished : PartResult

    /** [AddCodeViewModel.leave] ran while the part waited: nothing imported, nothing to show. */
    data object Stale : PartResult
}

/** A link code saved after its self-test (strongbox-self-test T12): its row opens with [code]. */
class OpenAfterSave(val id: String, val code: ShownCode)

/** The tracked export batch (§7.3): its id, its size and the indices already imported. */
private class Batch(val id: Int, val size: Int) {
    val done = HashSet<Int>()
}

/** The shown name of a pending entry: its default name (T25), or [unnamed]. */
fun pendingName(p: PendingEntry, unnamed: String): String = EntryText.defaultCodeName(p.issuer, p.userName).ifBlank { unnamed }
