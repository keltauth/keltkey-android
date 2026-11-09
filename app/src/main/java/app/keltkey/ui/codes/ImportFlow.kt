package app.keltkey.ui.codes

import app.keltkey.data.TotpChannel
import app.keltkey.totp.EntryText
import app.keltkey.totp.ExportCollection
import app.keltkey.totp.MigrationEntry

/*
 * The pure states and rules of the import screen (import-confirmation M1, T1, T11, §4.1), JVM-tested.
 */

/** One row of the import screen: the name the entry will be saved with (empty → `code_unnamed`) and its username. */
class ImportName(val name: String, val userName: String)

/** Why an entry of an export is not imported (import-confirmation T9, R2.2). */
enum class IgnoreReason { HOTP, UNKNOWN_TYPE, ALGORITHM, DIGITS, SECRET }

/** One row of the not-imported list. */
class IgnoredName(val name: String, val userName: String, val reason: IgnoreReason)

/** What the import screen shows (`CodesScreen.IMPORT`, import-confirmation T1). */
sealed interface ImportState {
    /** The list and the question (M1). */
    class Confirm(
        val id: String,
        val toImport: List<ImportName>,
        val ignored: List<IgnoredName>,
        val reminder: Reminder,
        val skippedSingle: Int,
        val skippedOther: Int,
    ) : ImportState

    /** The prompt passed; the keys are being imported. */
    class Importing(val count: Int, val reminder: Reminder) : ImportState

    /** The report. */
    class Done(val saved: Int, val failed: Int, val reminder: Reminder) : ImportState
}

/** What `MainActivity` prompts for: the collection [id] and the number of codes to import (T2). */
class ImportPrompt(val id: String, val count: Int)

object ImportFlow {
    /** The import screen of [c]: names by `EntryText.defaultCodeName(issuer, userName)`, reasons by [reason], [reminder] of its channels. */
    fun confirm(c: ExportCollection, skippedSingle: Int, skippedOther: Int): ImportState.Confirm = ImportState.Confirm(
        id = c.id,
        toImport = c.importable.map { ImportName(EntryText.defaultCodeName(it.entry.issuer, it.entry.userName), it.entry.userName) },
        ignored = c.ignored.map { e ->
            IgnoredName(EntryText.defaultCodeName(e.issuer, e.userName), e.userName, reason(e.kind) ?: IgnoreReason.SECRET)
        },
        reminder = reminder(c.channels),
        skippedSingle = skippedSingle,
        skippedOther = skippedOther,
    )

    /** null for `TOTP`; HOTP, UNKNOWN_TYPE, ALGORITHM, DIGITS, SECRET for the other kinds. */
    fun reason(kind: MigrationEntry.Kind): IgnoreReason? = when (kind) {
        MigrationEntry.Kind.TOTP -> null
        MigrationEntry.Kind.HOTP -> IgnoreReason.HOTP
        MigrationEntry.Kind.UNKNOWN_TYPE -> IgnoreReason.UNKNOWN_TYPE
        MigrationEntry.Kind.UNSUPPORTED_ALGORITHM -> IgnoreReason.ALGORITHM
        MigrationEntry.Kind.UNSUPPORTED_DIGITS -> IgnoreReason.DIGITS
        MigrationEntry.Kind.BAD_SECRET -> IgnoreReason.SECRET
    }

    /** `EXPORT` when any channel is `GALLERY` or `SHARED_IMAGE`, else `NONE` (totp-codes M42). */
    fun reminder(channels: Set<TotpChannel>): Reminder =
        if (TotpChannel.GALLERY in channels || TotpChannel.SHARED_IMAGE in channels) Reminder.EXPORT else Reminder.NONE

    /** Only for a `Confirm` with at least one entry to import, while nothing is busy. */
    fun promptRequest(state: ImportState?, busy: Boolean): ImportPrompt? =
        if (state is ImportState.Confirm && state.toImport.isNotEmpty() && !busy) ImportPrompt(state.id, state.toImport.size) else null

    /** A prompt for [confirmedId] still applies: [state] is a `Confirm` of that id and [collectionId] is that id (T11). */
    fun accepts(state: ImportState?, collectionId: String?, confirmedId: String): Boolean =
        state is ImportState.Confirm && state.id == confirmedId && collectionId == confirmedId
}
