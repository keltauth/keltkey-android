package app.keltkey.ui.codes

import android.text.format.DateUtils
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.keltkey.R
import app.keltkey.data.scheduledDeletion
import app.keltkey.ui.rowFocusTarget
import app.keltkey.ui.credentials.CODE_TEXTS
import app.keltkey.ui.credentials.EntryHeader
import app.keltkey.ui.credentials.EntryHeaderData
import app.keltkey.ui.credentials.GHOST_ALPHA
import app.keltkey.ui.credentials.HEADER_GAP
import app.keltkey.ui.credentials.HeaderIcon
import app.keltkey.ui.credentials.HeaderTrailing
import app.keltkey.ui.credentials.IconAction
import app.keltkey.ui.credentials.EntryStamp
import app.keltkey.ui.credentials.OriginMarker
import app.keltkey.ui.credentials.PasskeyAction
import app.keltkey.ui.credentials.SwipeRow
import app.keltkey.ui.credentials.countdownText
import app.keltkey.ui.credentials.listRowActions
import app.keltkey.ui.credentials.lookLabel
import java.time.ZoneId

/**
 * A row of the Codes list (totp-codes M34, §8.1), closed or open. Closed: the passkey row's format
 * through the shared [EntryHeader] with [CODE_TEXTS], the origin icon after the name (spoken, M44)
 * and, for a duplicate (same name and username, [showsStamp]), the creation stamp in italics at the end of the username line
 * ([rememberCreationStamp]); a ghost's header is dimmed and its
 * `auto_delete` marker stays at full opacity (G1f-M7). Open ([open] is this row's, §8.3): the shown code through
 * the shared [CodeDisplay] with the row's icon, a ghost's warning and the copy icon (talkback-focus-after-prompt
 * M19, §6.9), or *Key destroyed* for a broken entry (M37), on the background of §8.3's table.
 *
 * Every row with a key has a countdown bar along its bottom edge (strongbox-self-test M15, §8.1): the
 * open code's [CountdownBar] inside [CodeDisplay], or on a closed row, also in the trash, a muted [StepCountdownBar]
 * of the current time step; a destroyed row or a row without a key has none. For TalkBack (M16, §8.2) the open
 * row reads only the code, also in the trash, from [CodeDisplay]'s non-merging wrapper, without a live region
 * (talkback-focus-after-prompt M4, M10, T5, §6.6), and a closed row reads no time left. While TalkBack is on,
 * `MainActivity` moves TalkBack's focus early, by the row's test tag, to the opened row after its prompt and to
 * the new row after a save (talkback-focus-after-prompt M3, M6, M14, M17, §4.1, §5, §6.1, §6.3); the tag sits on
 * [CodeDisplay]'s clickable node while the row shows a code, else on the closed or destroyed row's clickable `Row`.
 *
 * A closed row, and a destroyed one, opens management by the "…" control at its end and by a long press (M19),
 * whose TalkBack label is `code_manage_a11y`. A row that shows a code has exactly one action
 * (talkback-focus-after-prompt M11): its click copies the code ([onCopy]), with the TalkBack label
 * `code_copy_a11y`; it has no long click, no custom actions and no "…" control, and its copy icon is a symbol
 * only, not a control. The row's click and long click and the "…" control claim the tap ([onClaim], T15), so
 * the Codes list's observer does not close the open row for them. The row sits in the shared [SwipeRow]: its
 * swipes, the held *Delete now* swipe
 * (G1f-M28) and the custom accessibility actions of a row without a code come from `PasskeyActions.kt` with the
 * code texts, exactly as `CredentialRow`'s (totp-codes §10.1, §10.2, T18); no state rule is written here.
 */
@Composable
fun CodeRow(
    item: CodeItem,
    showsStamp: Boolean,
    now: Long,
    /** The open row when it is this row's, else null. */
    open: OpenRow?,
    onTap: () -> Unit,
    onManage: () -> Unit,
    /** Copies the open row's code, on a click of the row that shows it; the row stays open (talkback-focus-after-prompt M11). */
    onCopy: () -> Unit,
    onClaim: () -> Unit,
    onAction: (PasskeyAction) -> Unit,
    awaitDeleteNowEnded: suspend (String) -> Unit,
) {
    val entity = item.entity
    val a11yActions = listRowActions(item.state).map { b ->
        CustomAccessibilityAction(stringResource(lookLabel(b.look, CODE_TEXTS))) { onAction(b.action); true }
    }
    val scheme = MaterialTheme.colorScheme
    val colors = when {
        open is OpenRow.Destroyed -> CardDefaults.cardColors(containerColor = scheme.error, contentColor = scheme.onError)
        open is OpenRow.Code && open.ghost ->
            CardDefaults.cardColors(containerColor = scheme.errorContainer, contentColor = scheme.onErrorContainer)
        else -> CardDefaults.cardColors()
    }
    // A destroyed row's click closes it and says nothing, a closed row's click shows the code.
    val clickLabel = if (open == null) stringResource(R.string.code_show_a11y) else null
    val manageLabel = stringResource(R.string.code_manage_a11y)

    SwipeRow(item.state, item.hasKey, entity.id, onAction, awaitDeleteNowEnded) {
        Card(Modifier.fillMaxWidth(), colors = colors) {
            if (open is OpenRow.Code) {
                // The shown code, the same element as the check screen's (talkback-focus-after-prompt M19, §6.9).
                val name = shownName(item, stringResource(R.string.code_unnamed))
                CodeDisplay(
                    name = name,
                    code = open.code,
                    expiresAt = open.expiresAt,
                    periodMillis = open.periodMillis,
                    focusTarget = rowFocusTarget(entity.id),
                    barColor = if (open.ghost) scheme.onErrorContainer else scheme.primary,
                    onCopy = { onClaim(); onCopy() },                   // the tap is claimed (totp-codes T15)
                    warning = if (open.ghost) stringResource(R.string.code_ghost_warning, entity.issuer.ifBlank { name }) else null,
                    leading = { HeaderIcon(item.icon, broken = !item.hasKey, IconAction.None, CODE_TEXTS) },
                )
            } else {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .semantics { customActions = a11yActions }
                        // The target of the early TalkBack focus move after a save, on this merging node (talkback-focus-after-prompt M14, §5).
                        .testTag(rowFocusTarget(entity.id))
                        .combinedClickable(
                            onClickLabel = clickLabel,
                            onClick = { onClaim(); onTap() },
                            onLongClickLabel = manageLabel,
                            onLongClick = { onClaim(); onManage() },
                        )
                        .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (open == null) ClosedContent(item, showsStamp, now) else OpenContent(item)
                    IconButton(onClick = { onClaim(); onManage() }) {
                        Icon(painterResource(R.drawable.ic_more_horiz), contentDescription = stringResource(R.string.code_manage))
                    }
                }
                if (open == null && item.hasKey) {
                    StepCountdownBar(entity.periodSeconds, scheme.onSurfaceVariant.copy(alpha = 0.38f))
                }
            }
        }
    }
}

@Composable
private fun RowScope.ClosedContent(item: CodeItem, showsStamp: Boolean, now: Long) {
    val entity = item.entity
    val stamp = if (showsStamp) rememberCreationStamp(entity.createdAt, ownLine = false) else null
    val origin = shownOrigin(entity.channel, entity.imported)
    val data = EntryHeaderData(
        name = shownName(item, stringResource(R.string.code_unnamed)),
        stamp = stamp,
        origin = OriginMarker(origin.icon, stringResource(origin.label), spoken = true),
        user = entity.userName.ifBlank { stringResource(CODE_TEXTS.unnamedAccount) },
        icon = item.icon,
        broken = !item.hasKey,
        attested = false,                                       // a code is never attested
    )
    val countdown = scheduledDeletion(entity.deletedAt, now)
    val ghostWords = countdown?.let { stringResource(CODE_TEXTS.ghostRowA11y, countdownText(it, CODE_TEXTS)) }
    EntryHeader(
        data, CODE_TEXTS, HeaderTrailing.None, IconAction.None,
        modifier = Modifier.weight(1f).then(if (countdown != null) Modifier.alpha(GHOST_ALPHA) else Modifier),
    )
    if (ghostWords != null) {
        Spacer(Modifier.width(8.dp))
        Icon(painterResource(R.drawable.ic_auto_delete), contentDescription = ghostWords) // full opacity (M7)
    }
}

/** §8.3's destroyed row: the icon, the name and *Key destroyed*; no dimming, no marker (M37). */
@Composable
private fun RowScope.OpenContent(item: CodeItem) {
    val name = shownName(item, stringResource(R.string.code_unnamed))
    Row(Modifier.weight(1f), verticalAlignment = Alignment.Top) {
        HeaderIcon(item.icon, broken = !item.hasKey, IconAction.None, CODE_TEXTS)
        Spacer(Modifier.width(HEADER_GAP))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.code_key_destroyed), style = MaterialTheme.typography.headlineSmall)
        }
    }
}

/**
 * A duplicate's stamp, in the row and on the details card ([ownLine]): the visible [creationStamp]
 * (`20261109T22:16:05`, local time), and for TalkBack the same moment as the phone's date and time
 * (language and 12/24-hour setting), so no digits string is read out.
 */
@Composable
fun rememberCreationStamp(createdAt: Long, ownLine: Boolean): EntryStamp {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(createdAt, ownLine, configuration) {
        EntryStamp(
            text = creationStamp(createdAt, ZoneId.systemDefault()),
            spoken = DateUtils.formatDateTime(
                context,
                createdAt,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME,
            ),
            ownLine = ownLine,
        )
    }
}
