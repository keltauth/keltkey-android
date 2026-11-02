package net.keltsch.keltkey.ui.credentials

import net.keltsch.keltkey.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The two text sets of the shared list, header, management and rename parts (totp-codes T29, §15).
 * Resource ints are compared with `assertTrue(a != b)` rather than `assertNotEquals`, which would bind
 * to the `(long, long)` overload.
 */
class EntryTextsTest {

    private fun fields(t: EntryTexts): List<Pair<String, Int>> = listOf(
        "deletedPill" to t.deletedPill,
        "brokenPill" to t.brokenPill,
        "ghostRowA11y" to t.ghostRowA11y,
        "recentlyDeletedHeader" to t.recentlyDeletedHeader,
        "labelCreated" to t.labelCreated,
        "labelLastUsed" to t.labelLastUsed,
        "labelScheduledDeletion" to t.labelScheduledDeletion,
        "scheduledDeletionNone" to t.scheduledDeletionNone,
        "never" to t.never,
        "unnamedAccount" to t.unnamedAccount,
        "restore" to t.restore,
        "delete" to t.delete,
        "deleteNow" to t.deleteNow,
        "countdownUnderAnHour" to t.countdownUnderAnHour,
        "countdownDays" to t.countdownDays,
        "countdownHours" to t.countdownHours,
        "editName" to t.editName,
        "editNameTitle" to t.editNameTitle,
        "editNameLabel" to t.editNameLabel,
        "nameDefault" to t.nameDefault,
        "nameErrorTooLong" to t.nameErrorTooLong,
        "nameErrorForbidden" to t.nameErrorForbidden,
        "nameBrokenA11y" to t.nameBrokenA11y,
        "pillA11y" to t.pillA11y,
        "refreshIcon" to t.refreshIcon,
        "refreshIconBusy" to t.refreshIconBusy,
        "searchClear" to t.searchClear,
    )

    @Test
    fun everyEntryTextsHasTwentySevenFields() {
        assertEquals(27, fields(PASSKEY_TEXTS).size)
    }

    @Test
    fun noCodeTextEqualsThePasskeyTextOfTheSameField() {
        val passkey = fields(PASSKEY_TEXTS).toMap()
        for ((name, code) in fields(CODE_TEXTS)) {
            assertTrue("$name: the code text must be its own key", code != passkey.getValue(name))
        }
    }

    @Test
    fun noCodeTextIsAnyPasskeyText() {
        val passkey = fields(PASSKEY_TEXTS).map { it.second }.toSet()
        for ((name, code) in fields(CODE_TEXTS)) {
            assertTrue("$name: the code text must not be a passkey key", code !in passkey)
        }
    }

    @Test
    fun passkeyTextsNameExactlyTheKeysThePasskeyScreensUsedBefore() {
        val expected = listOf(
            "deletedPill" to R.string.deleted_pill,
            "brokenPill" to R.string.broken_pill,
            "ghostRowA11y" to R.string.ghost_row_a11y,
            "recentlyDeletedHeader" to R.string.recently_deleted_header,
            "labelCreated" to R.string.label_created,
            "labelLastUsed" to R.string.label_last_used,
            "labelScheduledDeletion" to R.string.label_scheduled_deletion,
            "scheduledDeletionNone" to R.string.scheduled_deletion_none,
            "never" to R.string.never,
            "unnamedAccount" to R.string.unnamed_account,
            "restore" to R.string.restore,
            "delete" to R.string.delete,
            "deleteNow" to R.string.delete_now,
            "countdownUnderAnHour" to R.string.countdown_under_an_hour,
            "countdownDays" to R.plurals.countdown_days,
            "countdownHours" to R.plurals.countdown_hours,
            "editName" to R.string.edit_name,
            "editNameTitle" to R.string.edit_name_title,
            "editNameLabel" to R.string.edit_name_label,
            "nameDefault" to R.string.name_default,
            "nameErrorTooLong" to R.plurals.name_error_too_long,
            "nameErrorForbidden" to R.string.name_error_forbidden,
            "nameBrokenA11y" to R.string.name_broken_a11y,
            "pillA11y" to R.string.pill_a11y,
            "refreshIcon" to R.string.refresh_icon,
            "refreshIconBusy" to R.string.refresh_icon_busy,
            "searchClear" to R.string.search_clear,
        )
        assertEquals(expected, fields(PASSKEY_TEXTS))
    }

    @Test
    fun codeTextsNameTheCodeTwins() {
        val expected = listOf(
            "deletedPill" to R.string.code_deleted_pill,
            "brokenPill" to R.string.code_broken_pill,
            "ghostRowA11y" to R.string.code_ghost_row_a11y,
            "recentlyDeletedHeader" to R.string.codes_recently_deleted_header,
            "labelCreated" to R.string.code_label_created,
            "labelLastUsed" to R.string.code_label_last_used,
            "labelScheduledDeletion" to R.string.code_label_scheduled_deletion,
            "scheduledDeletionNone" to R.string.code_scheduled_deletion_none,
            "never" to R.string.code_never,
            "unnamedAccount" to R.string.code_unnamed_account,
            "restore" to R.string.code_restore,
            "delete" to R.string.code_delete,
            "deleteNow" to R.string.code_delete_now,
            "countdownUnderAnHour" to R.string.code_countdown_under_an_hour,
            "countdownDays" to R.plurals.code_countdown_days,
            "countdownHours" to R.plurals.code_countdown_hours,
            "editName" to R.string.code_edit_name,
            "editNameTitle" to R.string.code_edit_name_title,
            "editNameLabel" to R.string.code_edit_name_label,
            "nameDefault" to R.string.code_name_default,
            "nameErrorTooLong" to R.plurals.code_name_error_too_long,
            "nameErrorForbidden" to R.string.code_name_error_forbidden,
            "nameBrokenA11y" to R.string.code_name_broken_a11y,
            "pillA11y" to R.string.code_pill_a11y,
            "refreshIcon" to R.string.code_refresh_icon,
            "refreshIconBusy" to R.string.code_refresh_icon_busy,
            "searchClear" to R.string.codes_search_clear,
        )
        assertEquals(expected, fields(CODE_TEXTS))
    }
}
