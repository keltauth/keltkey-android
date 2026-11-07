package app.keltkey.ui.codes

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.keltkey.R
import app.keltkey.data.scheduledDeletion
import app.keltkey.totp.grouped
import app.keltkey.ui.credentials.CODE_TEXTS
import app.keltkey.ui.credentials.EntryHeader
import app.keltkey.ui.credentials.EntryHeaderData
import app.keltkey.ui.credentials.GHOST_ALPHA
import app.keltkey.ui.credentials.HEADER_GAP
import app.keltkey.ui.credentials.HeaderIcon
import app.keltkey.ui.credentials.HeaderTrailing
import app.keltkey.ui.credentials.IconAction
import app.keltkey.ui.credentials.OriginMarker
import app.keltkey.ui.credentials.PasskeyAction
import app.keltkey.ui.credentials.SwipeRow
import app.keltkey.ui.credentials.countdownText
import app.keltkey.ui.credentials.listRowActions
import app.keltkey.ui.credentials.lookLabel
import java.text.DateFormat
import java.util.Date

/**
 * A row of the Codes list (totp-codes M34, §8.1), closed or open. Closed: the passkey row's format
 * through the shared [EntryHeader] with [CODE_TEXTS], the origin icon after the name (spoken, M44)
 * and, for a repeated name ([showsDate], M33), the creation date in italics; a ghost's header is dimmed and its
 * `auto_delete` marker stays at full opacity (G1f-M7). Open ([open] is this row's, §8.3): the icon, the
 * name in small type at the top-start edge and the code in large type, or *Key destroyed* for a broken
 * entry (M37), on the background of §8.3's table, with the copy control (not for a destroyed row).
 *
 * Every row with a key has a countdown bar along its bottom edge (strongbox-self-test M15, §8.1): the
 * open code's [CountdownBar], or on a closed row, also in the trash, a muted [StepCountdownBar] of the
 * current time step; a destroyed row or a row without a key has none. For TalkBack (M16, §8.2) the open
 * row reads the code, the time left and the name, and a closed row with a key reads the time left last;
 * [requestFocus] moves the focus to the row (T14) and is then consumed ([onFocusConsumed]).
 *
 * The "…" control at the row's end and a long press open management (M19). The row's click and long
 * click and the copy and "…" controls claim the tap ([onClaim], T15), so the Codes list's observer
 * does not close the open row for them. The row sits in the shared [SwipeRow]: its swipes, the held
 * *Delete now* swipe
 * (G1f-M28) and the custom accessibility actions come from `PasskeyActions.kt` with the code texts,
 * exactly as `CredentialRow`'s (totp-codes §10.1, §10.2, T18); no state rule is written here.
 */
@Composable
fun CodeRow(
    item: CodeItem,
    showsDate: Boolean,
    now: Long,
    /** The open row when it is this row's, else null. */
    open: OpenRow?,
    onTap: () -> Unit,
    onManage: () -> Unit,
    /** Copies the open row's code; the row stays open (M14). */
    onCopy: () -> Unit,
    onClaim: () -> Unit,
    onAction: (PasskeyAction) -> Unit,
    awaitDeleteNowEnded: suspend (String) -> Unit,
    /** Move the focus to this row, once (strongbox-self-test T14). */
    requestFocus: Boolean,
    onFocusConsumed: () -> Unit,
) {
    val entity = item.entity
    val focus = remember { FocusRequester() }
    LaunchedEffect(requestFocus) {
        if (requestFocus) {
            focus.requestFocus()
            onFocusConsumed()
        }
    }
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
    // An open row's click closes it, so only a closed row says what a click does.
    val showLabel = stringResource(R.string.code_show_a11y)

    SwipeRow(item.state, item.hasKey, entity.id, onAction, awaitDeleteNowEnded) {
        Card(Modifier.fillMaxWidth(), colors = colors) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .semantics { customActions = a11yActions }
                    .combinedClickable(
                        onClickLabel = if (open == null) showLabel else null,
                        onClick = { onClaim(); onTap() },
                        onLongClick = { onClaim(); onManage() },
                    )
                    .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (open == null) {
                    ClosedContent(item, showsDate, now)
                    // The time left as the last part of the closed row's merged content (§8.2); no
                    // stateDescription, which TalkBack would announce at each change while focused.
                    if (item.hasKey) {
                        val seconds = rememberSecondsLeft(rememberStepEnd(entity.periodSeconds))
                        val timeLeft = pluralStringResource(R.plurals.code_time_left, seconds, seconds)
                        Spacer(Modifier.size(0.dp).semantics { contentDescription = timeLeft })
                    }
                } else {
                    OpenContent(item, open)
                }
                if (open is OpenRow.Code) {
                    IconButton(onClick = { onClaim(); onCopy() }) {
                        Icon(painterResource(R.drawable.ic_content_copy), contentDescription = stringResource(R.string.copy_code))
                    }
                }
                IconButton(onClick = { onClaim(); onManage() }) {
                    Icon(painterResource(R.drawable.ic_more_horiz), contentDescription = stringResource(R.string.code_manage))
                }
            }
            if (open is OpenRow.Code) {
                CountdownBar(open.expiresAt, open.periodMillis, if (open.ghost) scheme.onErrorContainer else scheme.primary)
            } else if (open == null && item.hasKey) {
                StepCountdownBar(entity.periodSeconds, scheme.onSurfaceVariant.copy(alpha = 0.38f))
            }
        }
    }
}

@Composable
private fun RowScope.ClosedContent(item: CodeItem, showsDate: Boolean, now: Long) {
    val entity = item.entity
    val dateFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    val origin = shownOrigin(entity.channel, entity.imported)
    val data = EntryHeaderData(
        name = shownName(item, stringResource(R.string.code_unnamed)),
        nameSuffix = if (showsDate) dateFormat.format(Date(entity.createdAt)) else null,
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

/**
 * §8.3's open row: the code (with the ghost warning above it) or *Key destroyed*; no dimming, no marker.
 * An open code reads `code_open_row_a11y` (the code, the time left, the name; strongbox-self-test §8.2)
 * on the code, and its name is not read on its own. A ghost's warning is shown above the code but read
 * last, after the name, as its own text, so no translation has to combine the two (strongbox-self-test R11.2).
 */
@Composable
private fun RowScope.OpenContent(item: CodeItem, open: OpenRow) {
    val name = shownName(item, stringResource(R.string.code_unnamed))
    Row(Modifier.weight(1f), verticalAlignment = Alignment.Top) {
        HeaderIcon(item.icon, broken = !item.hasKey, IconAction.None, CODE_TEXTS)
        Spacer(Modifier.width(HEADER_GAP))
        Column(Modifier.weight(1f)) {
            Text(
                name,
                if (open is OpenRow.Code) Modifier.clearAndSetSemantics { } else Modifier,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            when (open) {
                is OpenRow.Destroyed -> Text(
                    stringResource(R.string.code_key_destroyed),
                    style = MaterialTheme.typography.headlineSmall,
                )
                is OpenRow.Code -> {
                    val warning = if (open.ghost) stringResource(R.string.code_ghost_warning, item.entity.issuer.ifBlank { name }) else null
                    if (warning != null) {
                        // Shown above the code, read after it (the empty Box below).
                        Text(warning, Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.bodyMedium)
                    }
                    val seconds = rememberSecondsLeft(open.expiresAt)
                    val spoken = stringResource(
                        R.string.code_open_row_a11y,
                        stringResource(R.string.code_a11y, open.code.toList().joinToString(" ")),
                        pluralStringResource(R.plurals.code_time_left, seconds, seconds),
                        name,
                    )
                    Text(
                        grouped(open.code),
                        Modifier.clearAndSetSemantics { contentDescription = spoken },
                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Monospace),
                        maxLines = 1,
                    )
                    if (warning != null) Box(Modifier.semantics { contentDescription = warning })
                }
            }
        }
    }
}
