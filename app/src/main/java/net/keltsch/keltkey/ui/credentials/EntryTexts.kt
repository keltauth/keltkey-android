package net.keltsch.keltkey.ui.credentials

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import net.keltsch.keltkey.R

/**
 * The texts the shared list, header, management and rename parts show for one kind of entry
 * (totp-codes T29, §12): string and plural resource ids. [PASSKEY_TEXTS] names the keys the passkey
 * screens always used, so they render and read exactly as before; [CODE_TEXTS] names the code twins,
 * which every catalog folder translates with the grammar of its word for a TOTP code.
 */
class EntryTexts(
    @param:StringRes val deletedPill: Int,
    @param:StringRes val brokenPill: Int,
    @param:StringRes val ghostRowA11y: Int,
    @param:StringRes val recentlyDeletedHeader: Int,
    @param:StringRes val labelCreated: Int,
    @param:StringRes val labelLastUsed: Int,
    @param:StringRes val labelScheduledDeletion: Int,
    @param:StringRes val scheduledDeletionNone: Int,
    @param:StringRes val never: Int,
    @param:StringRes val unnamedAccount: Int,
    @param:StringRes val restore: Int,
    @param:StringRes val delete: Int,
    @param:StringRes val deleteNow: Int,
    @param:StringRes val countdownUnderAnHour: Int,
    @param:PluralsRes val countdownDays: Int,
    @param:PluralsRes val countdownHours: Int,
    @param:StringRes val editName: Int,
    @param:StringRes val editNameTitle: Int,
    @param:StringRes val editNameLabel: Int,
    @param:StringRes val nameDefault: Int,
    @param:PluralsRes val nameErrorTooLong: Int,
    @param:StringRes val nameErrorForbidden: Int,
    @param:StringRes val nameBrokenA11y: Int,
    @param:StringRes val pillA11y: Int,
    @param:StringRes val refreshIcon: Int,
    @param:StringRes val refreshIconBusy: Int,
    @param:StringRes val searchClear: Int,
)

/** The passkey keys, unchanged (T29). */
val PASSKEY_TEXTS = EntryTexts(
    deletedPill = R.string.deleted_pill,
    brokenPill = R.string.broken_pill,
    ghostRowA11y = R.string.ghost_row_a11y,
    recentlyDeletedHeader = R.string.recently_deleted_header,
    labelCreated = R.string.label_created,
    labelLastUsed = R.string.label_last_used,
    labelScheduledDeletion = R.string.label_scheduled_deletion,
    scheduledDeletionNone = R.string.scheduled_deletion_none,
    never = R.string.never,
    unnamedAccount = R.string.unnamed_account,
    restore = R.string.restore,
    delete = R.string.delete,
    deleteNow = R.string.delete_now,
    countdownUnderAnHour = R.string.countdown_under_an_hour,
    countdownDays = R.plurals.countdown_days,
    countdownHours = R.plurals.countdown_hours,
    editName = R.string.edit_name,
    editNameTitle = R.string.edit_name_title,
    editNameLabel = R.string.edit_name_label,
    nameDefault = R.string.name_default,
    nameErrorTooLong = R.plurals.name_error_too_long,
    nameErrorForbidden = R.string.name_error_forbidden,
    nameBrokenA11y = R.string.name_broken_a11y,
    pillA11y = R.string.pill_a11y,
    refreshIcon = R.string.refresh_icon,
    refreshIconBusy = R.string.refresh_icon_busy,
    searchClear = R.string.search_clear,
)

/** The code twins (T29, §12): the same English texts, their own keys. */
val CODE_TEXTS = EntryTexts(
    deletedPill = R.string.code_deleted_pill,
    brokenPill = R.string.code_broken_pill,
    ghostRowA11y = R.string.code_ghost_row_a11y,
    recentlyDeletedHeader = R.string.codes_recently_deleted_header,
    labelCreated = R.string.code_label_created,
    labelLastUsed = R.string.code_label_last_used,
    labelScheduledDeletion = R.string.code_label_scheduled_deletion,
    scheduledDeletionNone = R.string.code_scheduled_deletion_none,
    never = R.string.code_never,
    unnamedAccount = R.string.code_unnamed_account,
    restore = R.string.code_restore,
    delete = R.string.code_delete,
    deleteNow = R.string.code_delete_now,
    countdownUnderAnHour = R.string.code_countdown_under_an_hour,
    countdownDays = R.plurals.code_countdown_days,
    countdownHours = R.plurals.code_countdown_hours,
    editName = R.string.code_edit_name,
    editNameTitle = R.string.code_edit_name_title,
    editNameLabel = R.string.code_edit_name_label,
    nameDefault = R.string.code_name_default,
    nameErrorTooLong = R.plurals.code_name_error_too_long,
    nameErrorForbidden = R.string.code_name_error_forbidden,
    nameBrokenA11y = R.string.code_name_broken_a11y,
    pillA11y = R.string.code_pill_a11y,
    refreshIcon = R.string.code_refresh_icon,
    refreshIconBusy = R.string.code_refresh_icon_busy,
    searchClear = R.string.codes_search_clear,
)
