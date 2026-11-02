package net.keltsch.keltkey.ui.codes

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
import net.keltsch.keltkey.R
import net.keltsch.keltkey.data.TotpChannel
import net.keltsch.keltkey.totp.EntryText
import net.keltsch.keltkey.totp.ImportReport
import net.keltsch.keltkey.totp.KeptKey
import net.keltsch.keltkey.totp.MigrationPart
import net.keltsch.keltkey.totp.PendingEntry
import net.keltsch.keltkey.totp.PictureText
import net.keltsch.keltkey.totp.ScannedText
import net.keltsch.keltkey.totp.TotpImporter
import net.keltsch.keltkey.totp.TotpKeyException
import net.keltsch.keltkey.totp.TotpSettings
import net.keltsch.keltkey.totp.TotpSource
import net.keltsch.keltkey.totp.counterBytes
import net.keltsch.keltkey.totp.expiresAt
import net.keltsch.keltkey.totp.timeStep
import net.keltsch.keltkey.totp.truncate
import javax.crypto.Mac

/**
 * A message of the add and check screens (totp-codes §13). [toList] leaves the add screens for the
 * Codes list (the Welcome gate refused, or the check key vanished).
 */
class AddError(@param:StringRes val text: Int, val toList: Boolean)

/**
 * Adding a code (totp-codes §7): the import of a scanned or typed entry, the pending entry between the
 * imports and the verdict, and the check screen's [CheckFlow] state (T12). Activity-scoped:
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
    private val totpSettings: TotpSettings,
    /** Reads one received picture (§6.6): `QrImageReader.read`. */
    private val readPicture: suspend (Uri) -> PictureText,
    /** KeltKey's package name: a picture URI of KeltKey's own authorities is never opened (§7.7). */
    private val ownPackage: String,
    /** After *Code accepted* saved [PendingEntry]: `MainActivity` fetches a typed entry's site icon (§10.4). */
    private val onSaved: (PendingEntry) -> Unit,
    /** The user's ticked choices of an icon offer (M48): `MainActivity` hands them to `FaviconService`. */
    private val applyIconOffer: (IconOffer, download: Boolean, setDomain: Boolean) -> Unit,
    private val wallClock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    /** Incremented by back; an import started under an older value is stale. Main thread. */
    var generation: Int = 0
        private set

    private val _pending = MutableStateFlow<PendingEntry?>(null)

    /** The entry between its imports and the verdict; the check screen shows only while it is set (§7.1). */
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

    /** A *Code accepted* save is running; [leave] then leaves its aliases to it. Main thread. */
    private var saving = false

    private val _openAfterSave = MutableStateFlow<String?>(null)

    /**
     * The id of a code saved straight from a link (M45), whose management screen opens as the feedback;
     * [openedAfterSave] clears it once the screen is shown.
     */
    val openAfterSave: StateFlow<String?> = _openAfterSave.asStateFlow()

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
     * *Continue* on the text screen (§7.4): imports [source] for the check screen. The secret is zeroed
     * by `importForCheck` on every path; the start is undispatched, so its `use { }` is entered before
     * anything can cancel this job. The secret field is cleared once the import started.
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
     * Imports a scanned or typed [source] for the check screen in a job of its own (§7.3); a result of
     * an older [generation] is discarded. [onFailed] gets the message of a failure that still applies.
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
            _received.value = null
            _pending.value = result
            _check.value = CheckFlow.enter(result.strongBoxSucceeded)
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
     * [ScannedText.classify]: a TOTP code goes to the check screen, an export part is imported at once
     * (T9), anything else is a message. [sink] is the screen state it writes: the camera's [scan], or
     * [received] for pictures and links. The text is never logged or kept.
     */
    private fun dispatch(text: String, channel: TotpChannel, sink: (ScanState?) -> Unit) {
        val scanned = ScannedText.classify(text, channel)
        Log.i(TAG, "TOTP: scanned ${scanned.javaClass.simpleName}")
        val link = channel == TotpChannel.SHARED_LINK
        when (scanned) {
            is ScannedText.Totp -> if (link) {
                importDirect(scanned.source, sink)
            } else {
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
            is ScannedText.Migration ->
                importPart(scanned.part, channel, sink, reminder(channel, exportRead = true, codeRead = false))
            ScannedText.Hotp -> sink(ScanState.Message(R.string.hotp_unsupported))
            ScannedText.InvalidTotp -> sink(ScanState.Message(if (link) R.string.link_invalid_code else R.string.qr_invalid_code))
            ScannedText.NotTotp -> sink(ScanState.Message(if (link) R.string.link_invalid_code else R.string.qr_not_totp))
        }
    }

    /**
     * A single code from a link (M45): saved at once into the TEE without the check screen; then its
     * management screen opens ([openAfterSave]). A failure is a message on the result screen.
     */
    private fun importDirect(source: TotpSource, sink: (ScanState?) -> Unit) {
        val started = generation
        val issuer = source.issuer
        val imageUrl = source.imageUrl
        _busy.value = true
        sink(ScanState.Importing)
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            val id = try {
                importer.importDirect(source)
            } catch (e: TotpKeyException) {
                if (!CheckFlow.isStale(started, generation)) {
                    _busy.value = false
                    val error = importError(e.reason)
                    if (error.toList) {
                        sink(null)
                        _error.value = error
                    } else {
                        sink(ScanState.Message(error.text))
                    }
                }
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "TOTP: direct import failed (${e.javaClass.simpleName})")
                if (!CheckFlow.isStale(started, generation)) {
                    _busy.value = false
                    sink(ScanState.Message(R.string.code_error_import))
                }
                return@launch
            }
            val offer = iconOffer(id, imageUrl, issuer, domain = null)
            if (CheckFlow.isStale(started, generation)) return@launch    // saved; the user went elsewhere
            _busy.value = false
            sink(null)
            _openAfterSave.value = id
            showAfterSave(id, Reminder.NONE, offer, backup = true)   // a link had no check screen (M49)
        }
    }

    /**
     * One QR code of an export (§7.3, T9), with the batch rules and without touching any screen state:
     * imported at once into the TEE and saved; a part of the tracked batch that is already done
     * destroys its secrets and imports nothing; a part of another batch replaces the tracked one. The
     * tracked batch lives until *Done*, another batch, or the end of the process. A part that is not
     * [MigrationPart.isTrackable] ends any tracked batch and is imported without being tracked. Never
     * reads or writes [generation], [busy], [scan], [received] or [error].
     */
    private suspend fun importPartAwait(part: MigrationPart, channel: TotpChannel): PartResult {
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
            val result = importPartAwait(part, channel)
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
                            when (val result = importPartAwait(scanned.part, channel)) {
                                is PartResult.Imported -> {
                                    reports += result.report
                                    PictureOutcome.IMPORTED
                                }
                                is PartResult.Duplicate -> PictureOutcome.OTHER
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
        if (_scan.value is ScanState.Importing) return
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

    /** The alias whose code the check screen shows now, or null without a pending entry. */
    fun checkAlias(): String? {
        val p = _pending.value ?: return null
        return when (_check.value?.key) {
            CheckKey.STRONGBOX -> p.strongBoxAlias
            CheckKey.TEE -> p.teeAlias
            null -> null
        }
    }

    /** The check screen's automatic prompt starts (one per key, §7.6); a rotation does not repeat it. */
    fun autoPromptStarted() {
        _check.value = _check.value?.let(CheckFlow::autoPromptStarted)
    }

    /**
     * The check prompt for [alias] succeeded with [mac] (T7): reads the wall clock now, computes the code,
     * zeroes the HMAC output and shows the code. Returns false when the result no longer applies (the
     * user left or the key changed during the prompt) or no code could be computed. Main thread.
     */
    suspend fun codeShown(alias: String, startedGeneration: Int, mac: Mac): Boolean {
        val p = _pending.value ?: return false
        if (CheckFlow.isStale(startedGeneration, generation) || checkAlias() != alias) return false
        val now = wallClock()
        val step = timeStep(now, p.periodSeconds)
        val code = try {
            withContext(Dispatchers.IO) {
                val hmac = mac.doFinal(counterBytes(step))
                try {
                    truncate(hmac, p.digits)
                } finally {
                    hmac.fill(0)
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

    /** The check key vanished before its prompt (§13): the message, then both aliases go and the list shows. */
    fun checkKeyMissing() {
        _error.value = AddError(R.string.code_error_import, toList = true)
        leave()
    }

    /**
     * *Code accepted* (M8): saves with the shown key, deletes the other alias, resets the algorithm's
     * counter after a StrongBox success (M9). A failed save shows `code_error_save` and keeps the check
     * screen with its aliases (§13).
     */
    fun accept() {
        val s = _check.value ?: return
        val p = _pending.value ?: return
        if (_busy.value) return
        val outcome = CheckFlow.accepted(s) ?: return
        val started = generation
        _busy.value = true
        saving = true
        viewModelScope.launch {
            val keep = if (outcome.keep == CheckKey.STRONGBOX) KeptKey.STRONGBOX else KeptKey.TEE
            try {
                importer.save(p, keep, outcome.lastShownAt)
                if (outcome.resetFailures) withContext(Dispatchers.IO) { totpSettings.recordStrongBoxAccepted(p.algorithm) }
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

    /**
     * *Code rejected, retry* on the StrongBox key (M8, M9): the StrongBox alias goes, the algorithm's
     * counter counts up, and the TEE key's code follows after a new prompt; at three the stop dialog
     * comes first (`CheckState.stopOffer`).
     */
    fun rejectRetry() {
        val s = _check.value ?: return
        val p = _pending.value ?: return
        if (_busy.value) return
        val retry = CheckFlow.rejectedRetry(s, totpSettings.failures(p.algorithm)) ?: return
        _pending.value = withoutStrongBox(p)
        _check.value = retry.state
        viewModelScope.launch {
            importer.discardStrongBox(p)
            withContext(Dispatchers.IO) { totpSettings.recordRetry(p.algorithm) }
        }
    }

    /** The stop dialog was answered: [stop] stops StrongBox for the entry's algorithm (M9); the TEE code follows. */
    fun stopOfferAnswered(stop: Boolean) {
        val s = _check.value ?: return
        val p = _pending.value ?: return
        if (stop) viewModelScope.launch(Dispatchers.IO) { totpSettings.stop(p.algorithm) }
        _check.value = CheckFlow.stopOfferAnswered(s)
    }

    /** *Code rejected, cancel* on the TEE key: both aliases go, nothing is saved (R4.5). */
    fun rejectCancel() {
        val s = _check.value ?: return
        if (_busy.value) return
        if (CheckFlow.rejectedCancel(s) != null) leave()
    }

    /**
     * Back on an add, check or result screen (§7.1, §7.3): a running import or picture loop becomes
     * stale (it is not cancelled), a pending entry is discarded, the result is cleared, and the secret
     * field is cleared.
     */
    fun leave() {
        generation++
        _busy.value = false
        _scan.value = null
        _received.value = null
        secretText = ""
        val p = _pending.value
        _pending.value = null
        _check.value = null
        // A running save is not undone: it keeps its key, or discards both aliases itself if it fails.
        if (p != null && !saving) viewModelScope.launch { importer.discard(p) }
    }

    private fun withoutStrongBox(p: PendingEntry) = PendingEntry(
        id = p.id,
        strongBoxAlias = null,
        teeAlias = p.teeAlias,
        teeLevel = p.teeLevel,
        issuer = p.issuer,
        userName = p.userName,
        algorithm = p.algorithm,
        digits = p.digits,
        periodSeconds = p.periodSeconds,
        channel = p.channel,
        domain = p.domain,
        imageUrl = p.imageUrl,
    )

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
}

/** The tracked export batch (§7.3): its id, its size and the indices already imported. */
private class Batch(val id: Int, val size: Int) {
    val done = HashSet<Int>()
}

/** The shown name of a pending entry: its default name (T25), or [unnamed]. */
fun pendingName(p: PendingEntry, unnamed: String): String = EntryText.defaultCodeName(p.issuer, p.userName).ifBlank { unnamed }
