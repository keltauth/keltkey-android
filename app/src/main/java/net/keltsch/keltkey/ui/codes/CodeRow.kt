package net.keltsch.keltkey.ui.codes

import androidx.annotation.StringRes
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.keltsch.keltkey.R
import net.keltsch.keltkey.data.TotpOrigin
import net.keltsch.keltkey.data.scheduledDeletion
import net.keltsch.keltkey.totp.grouped
import net.keltsch.keltkey.ui.credentials.CODE_TEXTS
import net.keltsch.keltkey.ui.credentials.EntryHeader
import net.keltsch.keltkey.ui.credentials.EntryHeaderData
import net.keltsch.keltkey.ui.credentials.GHOST_ALPHA
import net.keltsch.keltkey.ui.credentials.HEADER_GAP
import net.keltsch.keltkey.ui.credentials.HeaderIcon
import net.keltsch.keltkey.ui.credentials.HeaderTrailing
import net.keltsch.keltkey.ui.credentials.IconAction
import net.keltsch.keltkey.ui.credentials.PasskeyAction
import net.keltsch.keltkey.ui.credentials.SwipeRow
import net.keltsch.keltkey.ui.credentials.countdownText
import net.keltsch.keltkey.ui.credentials.listRowActions
import net.keltsch.keltkey.ui.credentials.lookLabel
import java.text.DateFormat
import java.util.Date

/**
 * A row of the Codes list (totp-codes M34, §8.1), closed or open. Closed: the passkey row's format
 * through the shared [EntryHeader] with [CODE_TEXTS], the origin tag after the name and, for a repeated
 * name ([showsDate], M33), the creation date in italics; a ghost's header is dimmed and its
 * `auto_delete` marker stays at full opacity (G1f-M7). Open ([open] is this row's, §8.3): the icon, the
 * name in small type at the top-start edge and the code in large type, or *Key destroyed* for a broken
 * entry (M37), on the background of §8.3's table, with the copy control (not for a destroyed row) and
 * the countdown bar along the bottom edge.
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
    // An open row's click closes it, so only a closed row says what a click does.
    val showLabel = stringResource(R.string.code_show_a11y)

    SwipeRow(item.state, item.hasKey, entity.id, onAction, awaitDeleteNowEnded) {
        Card(Modifier.fillMaxWidth(), colors = colors) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .semantics { customActions = a11yActions }
                    .combinedClickable(
                        onClickLabel = if (open == null) showLabel else null,
                        onClick = { onClaim(); onTap() },
                        onLongClick = { onClaim(); onManage() },
                    )
                    .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (open == null) ClosedContent(item, showsDate, now) else OpenContent(item, open)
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
            }
        }
    }
}

@Composable
private fun RowScope.ClosedContent(item: CodeItem, showsDate: Boolean, now: Long) {
    val entity = item.entity
    val dateFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    val data = EntryHeaderData(
        name = shownName(item, stringResource(R.string.code_unnamed)),
        nameSuffix = if (showsDate) dateFormat.format(Date(entity.createdAt)) else null,
        tag = stringResource(originLabel(entity.origin)),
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

/** §8.3's open row: the code (with the ghost warning above it) or *Key destroyed*; no dimming, no marker. */
@Composable
private fun RowScope.OpenContent(item: CodeItem, open: OpenRow) {
    val name = shownName(item, stringResource(R.string.code_unnamed))
    Row(Modifier.weight(1f), verticalAlignment = Alignment.Top) {
        HeaderIcon(item.icon, broken = !item.hasKey, IconAction.None, CODE_TEXTS)
        Spacer(Modifier.width(HEADER_GAP))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            when (open) {
                is OpenRow.Destroyed -> Text(
                    stringResource(R.string.code_key_destroyed),
                    style = MaterialTheme.typography.headlineSmall,
                )
                is OpenRow.Code -> {
                    if (open.ghost) {
                        Text(
                            stringResource(R.string.code_ghost_warning, item.entity.issuer.ifBlank { name }),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    val spoken = stringResource(R.string.code_a11y, open.code.toList().joinToString(" "))
                    Text(
                        grouped(open.code),
                        Modifier.semantics { contentDescription = spoken },
                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Monospace),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** The origin tag's text (M3). */
@StringRes
fun originLabel(origin: TotpOrigin): Int = when (origin) {
    TotpOrigin.QR -> R.string.origin_qr
    TotpOrigin.TYPED -> R.string.origin_typed
    TotpOrigin.IMPORTED -> R.string.origin_imported
}
