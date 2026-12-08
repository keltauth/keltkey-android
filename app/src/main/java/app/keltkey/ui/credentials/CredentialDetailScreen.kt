package app.keltkey.ui.credentials

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.keltkey.R
import app.keltkey.data.AttestationTag
import app.keltkey.data.scheduledDeletion
import app.keltkey.keystore.SecurityLevel
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date

/**
 * One passkey on its own screen (design §11): the shared two-line header with the rename pencil, the
 * status pills and the label/value table, all indented to the header text so the icon keeps its
 * own column at the top left (R4.7). The top bar's actions follow the passkey's state (`cardButtons`).
 * Below the card, a passkey whose key is gone shows `RecoveryBox` with the recovery steps
 * (setup-settings-info-tabs M35).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
// ExperimentalMaterial3Api: TopAppBar, BasicAlertDialog. ExperimentalLayoutApi: FlowRow in Pills (§2, §11.2).
@Composable
fun CredentialDetailScreen(
    item: CredentialItem,
    now: Long,
    onBack: () -> Unit,
    onAction: (PasskeyAction) -> Unit,
    onRename: (String) -> Unit,
    refreshing: Boolean,
    /** A refresh of the icon; [confirmed] only from *Download* in the confirmation (network-on-request T4). */
    onRefreshIcon: (confirmed: Boolean) -> Unit,
    /** *Confirm before downloading a site icon* (network-on-request M3): on, a tap asks first; off, it downloads at once. */
    confirmIconTaps: Boolean,
    /** *Download* with the box ticked: turns the confirmation off (T4). */
    onSkipIconTapConfirmation: () -> Unit,
) {
    val texts = PASSKEY_TEXTS                               // the passkey keys, unchanged (totp-codes T29)
    var explain by remember { mutableStateOf<PillExplanation?>(null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var askIconTap by rememberSaveable { mutableStateOf(false) }
    // Not `state`: the explanation dialog below already names its PillExplanation that.
    val passkeyState = item.state
    val countdownWords = scheduledDeletion(item.entity.deletedAt, now)?.let { countdownText(it, texts) }
    // Broken passkeys are excluded from refresh (M8): no badge, no click. The prohibition sign is
    // not decided here — it follows !item.hasKey inside the header, in the list too (M10).
    val iconAction = if (item.hasKey) {
        IconAction.Refresh(refreshing) { if (confirmIconTaps) askIconTap = true else onRefreshIcon(false) }
    } else {
        IconAction.None
    }

    Scaffold(
        topBar = {
            TopAppBar(
                // The stored display name, repeating the header line below on purpose (M17, T10). No style
                // override, so the title is NOT struck through for a broken passkey —
                // `brokenCue()` stays private to CredentialHeader.kt, which keeps the
                // strike-through cue in exactly one location (M9, D21) and cannot leak up here.
                // The M3 title slot sets neither maxLines nor overflow, so a long name needs both.
                title = {
                    Text(
                        item.entity.displayName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    // Per state (passkey-trash M6). Moving to the trash goes back at once, as the row
                    // stays; a deletion for good returns through the route's vanish effect (T15).
                    cardButtons(passkeyState).forEach { b ->
                        IconButton(onClick = { onAction(b.action); if (b.action == PasskeyAction.MOVE_TO_TRASH) onBack() }) {
                            TopBarIcon(b.look, texts)
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
        ) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    CredentialHeader(
                        item,
                        if (canEditName(passkeyState)) HeaderTrailing.Edit { editing = true } else HeaderTrailing.None,
                        iconAction,
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(
                        Modifier.padding(start = headerIconColumnWidth(iconAction) + HEADER_GAP),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Pills(item, countdownWords, texts, onExplain = { explain = it })
                        PropertyTable(item, countdownWords, texts)
                    }
                }
            }
            // A broken passkey, in the trash or not, shows how to recover it (setup-settings-info-tabs M35).
            if (!item.hasKey) {
                val productName = stringResource(R.string.product_name)
                Spacer(Modifier.height(16.dp))
                RecoveryBox(
                    stringResource(R.string.recovery_heading),
                    listOf(
                        stringResource(R.string.recovery_intro),
                        stringResource(R.string.recovery_step_sign_in, productName),
                        stringResource(R.string.recovery_steps, productName),
                    ),
                )
            }
        }
    }

    if (editing && canEditName(passkeyState)) {
        DisplayNameDialog(
            current = item.entity.displayName,
            texts = texts,
            onDismiss = { editing = false },
            onConfirm = { onRename(it); editing = false },
        )
    }

    // The tap confirmation (network-on-request §4.3): Download passes confirmed = true; a ticked box turns it off.
    if (askIconTap) {
        IconTapDialog(
            host = item.entity.rpId,
            onDownload = { skip -> askIconTap = false; if (skip) onSkipIconTapConfirmation(); onRefreshIcon(true) },
            onDismiss = { askIconTap = false },
        )
    }

    explain?.let { state ->
        if (state.takesCountdown && countdownWords == null) {
            // The passkey stopped being a ghost while its explanation was open: never show a raw %1$s.
            LaunchedEffect(Unit) { explain = null }
        } else {
            val title = stringResource(state.title)
            val body = when {
                state.takesCountdown -> stringResource(state.body, countdownWords!!)
                state.takesProductName -> stringResource(state.body, stringResource(R.string.product_name))
                else -> stringResource(state.body)
            }
            val a11y = stringResource(R.string.explain_a11y, title, body)
            BasicAlertDialog(onDismissRequest = { explain = null }) {
                Surface(
                    shape = AlertDialogDefaults.shape,
                    color = AlertDialogDefaults.containerColor,
                    tonalElevation = AlertDialogDefaults.TonalElevation,
                    modifier = Modifier
                        .clickable(
                            onClick = { explain = null },
                            onClickLabel = stringResource(R.string.explain_dismiss),
                        )
                        .semantics(mergeDescendants = true) { contentDescription = a11y },
                ) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(title, style = MaterialTheme.typography.titleLarge)
                        Text(body, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

/**
 * Status pills, never action chips (M13): every `onClick` is `onExplain(…)`. There is no
 * destructive lambda in scope to call, which makes that invariant structural rather than a
 * convention (§14.3). Chips 1 and 2 are an if/else on `hasKey` — never both (M11).
 *
 * Touch target (R2.10): §11.2's **first** branch applies. `Modifier.minimumInteractiveComponentSize()`
 * resolves in the material3 behind Compose BOM 2026.09.00 and is not deprecated there (verified at
 * build time: it compiles with no deprecation warning), so every pill reserves a 48 dp target
 * without growing beyond the chip's 32 dp visual height. Device check 32 judges the result.
 */
@OptIn(ExperimentalLayoutApi::class)                                           // FlowRow
@Composable
private fun Pills(item: CredentialItem, countdownWords: String?, texts: EntryTexts, onExplain: (PillExplanation) -> Unit) {
    val e = item.entity
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (item.hasKey) {
            val levelLabel = stringResource(e.securityLevel.label)
            val levelDesc = stringResource(texts.pillA11y, levelLabel)
            AssistChip(
                onClick = { onExplain(PillExplanation.of(e.securityLevel)) },
                label = { Text(levelLabel) },
                // insecure-build M6, T10: a key in software shows the crossed-out padlock in the error colour.
                leadingIcon = if (e.securityLevel == SecurityLevel.SOFTWARE) {
                    {
                        Icon(
                            painterResource(R.drawable.ic_no_encryption),
                            contentDescription = null,
                            Modifier.size(AssistChipDefaults.IconSize),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                } else {
                    null
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .semantics(mergeDescendants = true) { contentDescription = levelDesc },
            )
        } else {
            // A status pill: it explains the state and neither deletes nor opens the delete
            // confirmation, which lives in the top app bar (M13, D13). Error colours unchanged.
            val brokenLabel = stringResource(texts.brokenPill)
            val brokenDesc = stringResource(texts.pillA11y, brokenLabel)
            AssistChip(
                onClick = { onExplain(PillExplanation.BROKEN) },
                label = { Text(brokenLabel) },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    labelColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .semantics(mergeDescendants = true) { contentDescription = brokenDesc },
            )
        }
        // One lookup decides both whether chip 3 appears (null iff not attested) and which of the
        // two attested sentences it opens. The label is `attestation_pill` either way: a single
        // "Attested" pill, two explanations (M16).
        PillExplanation.ofAttested(e.attestation)?.let { attested ->
            val attestedLabel = stringResource(R.string.attestation_pill)
            val attestedDesc = stringResource(texts.pillA11y, attestedLabel)
            AssistChip(
                onClick = { onExplain(attested) },
                label = { Text(attestedLabel) },
                // The `verified` icon after the name, explained by the word next to it (totp-codes M46).
                leadingIcon = {
                    Icon(
                        painterResource(R.drawable.ic_verified),
                        contentDescription = null,
                        Modifier.size(AssistChipDefaults.IconSize),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .semantics(mergeDescendants = true) { contentDescription = attestedDesc },
            )
        }
        // The card's only ghost cue (passkey-trash M8, T16): default colours, as Broken keeps the error ones.
        if (countdownWords != null) {
            val deletedLabel = stringResource(texts.deletedPill)
            val deletedDesc = stringResource(texts.pillA11y, deletedLabel)
            AssistChip(
                onClick = { onExplain(PillExplanation.ofTrash(item.hasKey)) },
                label = { Text(deletedLabel) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .semantics(mergeDescendants = true) { contentDescription = deletedDesc },
            )
        }
    }
}

/**
 * A top-bar action's icon and words (passkey-trash M6); the action itself comes from `cardButtons`, the
 * words from the entry kind's [texts] (totp-codes T29). Shared with the code management screen.
 */
@Composable
internal fun TopBarIcon(look: ButtonLook, texts: EntryTexts) {
    when (look) {
        // `error` is the destructive role in both of Theme.kt's dynamic schemes,
        // so one expression is tone-correct in light and dark (M17). A literal red
        // would be wrong: colors.xml is generator-owned (D10).
        ButtonLook.DELETE -> Icon(
            Icons.Filled.Delete,
            stringResource(texts.delete),
            tint = MaterialTheme.colorScheme.error,
        )
        ButtonLook.RESTORE -> Icon(painterResource(R.drawable.ic_restore_from_trash), stringResource(texts.restore))
        ButtonLook.DELETE_NOW -> Icon(
            painterResource(R.drawable.ic_delete_forever),
            stringResource(texts.deleteNow),
            tint = MaterialTheme.colorScheme.error,
        )
    }
}

/**
 * The six properties as a true two-column layout (D12): one measured label width for every row,
 * so all values start at the same x and a long one — typically `URL:` — wraps in its own column.
 */
@Composable
private fun PropertyTable(item: CredentialItem, countdownWords: String?, texts: EntryTexts) {
    val e = item.entity
    val dateFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    val locale = LocalConfiguration.current.locales[0]
    val numberFormat = remember(locale) { NumberFormat.getIntegerInstance(locale) } // "1,234" / "1.234"
    val rows = listOf(
        stringResource(texts.labelCreated) to dateFormat.format(Date(e.createdAt)),
        stringResource(texts.labelLastUsed) to
            (e.lastUsedAt?.let { dateFormat.format(Date(it)) } ?: stringResource(texts.never)),
        stringResource(R.string.label_sign_counter) to numberFormat.format(e.signCount),
        stringResource(R.string.label_attestation_tag) to tagValue(e.attestation),
        // The real rpId, verbatim — never the normalized name (R4.8).
        stringResource(R.string.label_url) to e.rpId,
        stringResource(texts.labelScheduledDeletion) to
            (countdownWords ?: stringResource(texts.scheduledDeletionNone)),
    )
    val style = MaterialTheme.typography.bodySmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints {
        val widest = remember(rows, style, density) {
            with(density) { rows.maxOf { measurer.measure(it.first, style).size.width }.toDp() }
        }
        val labelWidth = minOf(widest, maxWidth / 2)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rows.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        label,
                        Modifier.width(labelWidth),
                        style = style,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(value, Modifier.weight(1f), style = style)
                }
            }
        }
    }
}

/** The `Attestation tag:` value: the plain display string (totp-codes M43); the `verified` icon is the header's. */
@Composable
private fun tagValue(tag: AttestationTag): String = stringResource(tag.label())

/** The display string of a stored tag (design §8.1). Display strings live only in strings.xml. */
@StringRes
private fun AttestationTag.label(): Int = when (this) {
    AttestationTag.ANDROID_KEY -> R.string.attestation_tag_android_key
    AttestationTag.NONE -> R.string.attestation_tag_none
    AttestationTag.ANDROID_KEY_VIA_CLIENT -> R.string.attestation_tag_android_key_via_client
}
