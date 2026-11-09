package app.keltkey.ui.codes

import app.keltkey.data.TotpChannel

/*
 * The pure rules for received pictures and links (totp-codes §7.7, T31, T33, T34, M42), JVM-tested.
 */

/** At most this many pictures are read from one pick or share (T31, T34). */
const val MAX_PICTURES = 20

/** A longer link is not read (§14). */
const val MAX_LINK_LENGTH = 8192

enum class PictureCount { NONE, ONE, SEVERAL, TOO_MANY }

/** 0, 1, 2..[MAX_PICTURES], more. */
fun pictureCount(n: Int): PictureCount = when {
    n <= 0 -> PictureCount.NONE
    n == 1 -> PictureCount.ONE
    n <= MAX_PICTURES -> PictureCount.SEVERAL
    else -> PictureCount.TOO_MANY
}

/**
 * Whether a received picture's URI may be opened: scheme `content` (in any case), and an authority that
 * is neither missing nor [ownPackage] nor one of its sub-authorities (`"$ownPackage."…`). A user prefix
 * (`10@media`, as Android writes cross-profile URIs) is ignored for the comparison, so `0@<ownPackage>…`
 * is refused like `<ownPackage>…` while another profile's provider stays accepted.
 */
fun acceptsShareUri(scheme: String?, authority: String?, ownPackage: String): Boolean {
    if (!scheme.equals("content", ignoreCase = true) || authority == null) return false
    val host = authority.replaceFirst(USER_PREFIX, "")
    return host.isNotEmpty() && host != ownPackage && !host.startsWith("$ownPackage.")
}

/** The `<userId>@` prefix of a content authority. */
private val USER_PREFIX = Regex("^\\d+@")

/** Whether a link is read at all: at most [MAX_LINK_LENGTH] characters, `otpauth://` or `otpauth-migration://` in any case. */
fun acceptsLink(text: String): Boolean =
    text.length <= MAX_LINK_LENGTH &&
        (text.startsWith("otpauth://", ignoreCase = true) || text.startsWith("otpauth-migration://", ignoreCase = true))

/** What one of several pictures gave (§7.7): a part [COLLECTED] into the export (import-confirmation §4.4), a single code, or anything else. */
enum class PictureOutcome { COLLECTED, SINGLE_CODE, OTHER }

/** The delete-the-picture reminder (M42): none, the check screen's card, or the result screen's red card. */
enum class Reminder { NONE, CODE, EXPORT }

/** [Reminder.NONE] unless [channel] is a picture (`GALLERY`, `SHARED_IMAGE`); then `EXPORT` if [exportRead], `CODE` if [codeRead]. */
fun reminder(channel: TotpChannel, exportRead: Boolean, codeRead: Boolean): Reminder = when {
    channel != TotpChannel.GALLERY && channel != TotpChannel.SHARED_IMAGE -> Reminder.NONE
    exportRead -> Reminder.EXPORT
    codeRead -> Reminder.CODE
    else -> Reminder.NONE
}

/** The current export collection after several pictures (import-confirmation T8, §4.4): parts read, its size, its reminder. */
class Progress(val done: Int, val size: Long, val reminder: Reminder) {
    val complete: Boolean get() = done >= size
}

/** How several pictures end (import-confirmation T8, §4.4). */
sealed interface SeveralEnd {
    /** The collection is complete: the import screen follows, with these skip counts. */
    class Confirm(val skippedSingle: Int, val skippedOther: Int) : SeveralEnd

    /** The result screen shows [state]. */
    class Show(val state: ScanState) : SeveralEnd
}

/**
 * The end of several pictures (import-confirmation T8, §4.4), by the **current** collection's [progress]
 * (null without one) and the pictures' [outcomes]: complete → [SeveralEnd.Confirm]; parts missing →
 * [ScanState.Collected] with the progress's reminder and the skip counts; no collection → [ScanState.Skipped].
 */
fun severalEnd(progress: Progress?, outcomes: List<PictureOutcome>): SeveralEnd {
    val single = outcomes.count { it == PictureOutcome.SINGLE_CODE }
    val other = outcomes.count { it == PictureOutcome.OTHER }
    return when {
        progress == null -> SeveralEnd.Show(ScanState.Skipped(single, other))
        progress.complete -> SeveralEnd.Confirm(single, other)
        else -> SeveralEnd.Show(ScanState.Collected(progress.done, progress.size, progress.reminder, single, other))
    }
}
