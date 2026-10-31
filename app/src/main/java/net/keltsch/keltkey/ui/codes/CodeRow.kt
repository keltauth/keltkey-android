package net.keltsch.keltkey.ui.codes

import androidx.annotation.StringRes
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import net.keltsch.keltkey.R
import net.keltsch.keltkey.data.TotpOrigin
import net.keltsch.keltkey.data.scheduledDeletion
import net.keltsch.keltkey.ui.credentials.CODE_TEXTS
import net.keltsch.keltkey.ui.credentials.EntryHeader
import net.keltsch.keltkey.ui.credentials.EntryHeaderData
import net.keltsch.keltkey.ui.credentials.GHOST_ALPHA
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
 * A closed row of the Codes list (totp-codes M34, §8.1): the passkey row's format through the shared
 * [EntryHeader] with [CODE_TEXTS], the origin tag after the name and, for a repeated name ([showsDate],
 * M33), the creation date in italics; a ghost's header is dimmed and its `auto_delete` marker stays at
 * full opacity (G1f-M7). The "…" control at the row's end and a long press open management (M19). The
 * row sits in the shared [SwipeRow]: its swipes, the held *Delete now* swipe (G1f-M28) and the custom
 * accessibility actions come from `PasskeyActions.kt` with the code texts, exactly as `CredentialRow`'s
 * (totp-codes §10.1, §10.2, T18); no state rule is written here.
 */
@Composable
fun CodeRow(
    item: CodeItem,
    showsDate: Boolean,
    now: Long,
    onTap: () -> Unit,
    onManage: () -> Unit,
    onAction: (PasskeyAction) -> Unit,
    awaitDeleteNowEnded: suspend (String) -> Unit,
) {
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
    val a11yActions = listRowActions(item.state).map { b ->
        CustomAccessibilityAction(stringResource(lookLabel(b.look, CODE_TEXTS))) { onAction(b.action); true }
    }

    SwipeRow(item.state, item.hasKey, entity.id, onAction, awaitDeleteNowEnded) {
        Card(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .semantics { customActions = a11yActions }
                    .combinedClickable(onClick = onTap, onLongClick = onManage)
                    .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EntryHeader(
                    data, CODE_TEXTS, HeaderTrailing.None, IconAction.None,
                    modifier = Modifier.weight(1f).then(if (countdown != null) Modifier.alpha(GHOST_ALPHA) else Modifier),
                )
                if (ghostWords != null) {
                    Spacer(Modifier.width(8.dp))
                    Icon(painterResource(R.drawable.ic_auto_delete), contentDescription = ghostWords) // full opacity (M7)
                }
                IconButton(onClick = onManage) {
                    Icon(painterResource(R.drawable.ic_more_horiz), contentDescription = stringResource(R.string.code_manage))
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
