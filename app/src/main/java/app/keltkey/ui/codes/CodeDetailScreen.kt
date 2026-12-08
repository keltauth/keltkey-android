package app.keltkey.ui.codes

import androidx.annotation.DrawableRes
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.keltkey.R
import app.keltkey.data.TotpChannel
import app.keltkey.data.scheduledDeletion
import app.keltkey.ui.credentials.CODE_TEXTS
import app.keltkey.ui.credentials.DisplayNameDialog
import app.keltkey.ui.credentials.EntryHeader
import app.keltkey.ui.credentials.EntryHeaderData
import app.keltkey.ui.credentials.HEADER_GAP
import app.keltkey.ui.credentials.HeaderTrailing
import app.keltkey.ui.credentials.IconAction
import app.keltkey.ui.credentials.IconTapDialog
import app.keltkey.ui.credentials.OriginMarker
import app.keltkey.ui.credentials.PasskeyAction
import app.keltkey.ui.credentials.PillExplanation
import app.keltkey.ui.credentials.RecentlyDeletedHeader
import app.keltkey.ui.credentials.RecoveryBox
import app.keltkey.ui.credentials.TopBarIcon
import app.keltkey.ui.credentials.canEditName
import app.keltkey.ui.credentials.cardButtons
import app.keltkey.ui.credentials.countdownText
import app.keltkey.ui.credentials.headerIconColumnWidth
import java.text.DateFormat
import java.util.Date

/**
 * One TOTP code's management screen (totp-codes §10.3, M19, M29, M30), as `CredentialDetailScreen`: the
 * top bar with the name and the per-state actions (`cardButtons`), the shared header with the rename
 * pencil and the icon refresh, the status pills and the label/value table, every text from [CODE_TEXTS]
 * or a code key. A ghost shows no pencil and no *Edit domain* (R12.3); the refresh appears only with a
 * key and a domain. Below the card, a code with a key shows where copies of its key may exist (`CopiesBox`),
 * a broken code how to recover it (`RecoveryBox`, setup-settings-info-tabs M35).
 */
@OptIn(ExperimentalMaterial3Api::class)                 // TopAppBar, BasicAlertDialog
@Composable
fun CodeDetailScreen(
    item: CodeItem,
    /** A duplicate (same name and username, [duplicateStamps]): the header shows the creation stamp on its own line below the username. */
    showsStamp: Boolean,
    now: Long,
    onBack: () -> Unit,
    onAction: (PasskeyAction) -> Unit,
    onRename: (String) -> Unit,
    onSetDomain: (input: String, download: Boolean) -> Unit,
    refreshing: Boolean,
    /** A refresh of the icon; [confirmed] only from *Download* in the confirmation (network-on-request T4). */
    onRefreshIcon: (confirmed: Boolean) -> Unit,
    /** *Confirm before downloading a site icon* (network-on-request M3): on, a tap asks first; off, it downloads at once. */
    confirmIconTaps: Boolean,
    /** *Download* with the box ticked: turns the confirmation off (T4). */
    onSkipIconTapConfirmation: () -> Unit,
) {
    val texts = CODE_TEXTS
    val entity = item.entity
    var explain by remember { mutableStateOf<PillExplanation?>(null) }
    var editingName by rememberSaveable { mutableStateOf(false) }
    var editingDomain by rememberSaveable { mutableStateOf(false) }
    var askIconTap by rememberSaveable { mutableStateOf(false) }
    val codeState = item.state
    val editable = canEditName(codeState)                   // not a ghost
    val countdownWords = scheduledDeletion(entity.deletedAt, now)?.let { countdownText(it, texts) }
    val iconAction = if (item.hasKey && entity.domain != null) {
        IconAction.Refresh(refreshing) { if (confirmIconTaps) askIconTap = true else onRefreshIcon(false) }
    } else {
        IconAction.None
    }
    val name = shownName(item, stringResource(R.string.code_unnamed))

    Scaffold(
        topBar = {
            TopAppBar(
                // Never struck through, as on the passkey card: the broken cue lives in the header only.
                title = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    // Moving to the trash goes back at once; a deletion for good returns through the
                    // route's vanish effect, as on the passkey card.
                    cardButtons(codeState).forEach { b ->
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
                    val origin = shownOrigin(entity.channel, entity.imported)
                    EntryHeader(
                        EntryHeaderData(
                            name = name,
                            stamp = if (showsStamp) rememberCreationStamp(entity.createdAt, ownLine = true) else null,
                            origin = OriginMarker(origin.icon, stringResource(origin.label), spoken = false),  // the pill and the row say it
                            user = entity.userName.ifBlank { stringResource(texts.unnamedAccount) },
                            icon = item.icon,
                            broken = !item.hasKey,
                            attested = false,                       // a code is never attested
                        ),
                        texts,
                        if (editable) HeaderTrailing.Edit { editingName = true } else HeaderTrailing.None,
                        iconAction,
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(
                        Modifier.padding(start = headerIconColumnWidth(iconAction) + HEADER_GAP),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Pills(item, countdownWords, onExplain = { explain = it })
                        PropertyTable(item, countdownWords, onEditDomain = if (editable) ({ editingDomain = true }) else null)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            // A broken code shows how to recover instead of where copies may exist (setup-settings-info-tabs M35).
            if (item.hasKey) {
                CopiesBox(entity.channel, entity.imported)
            } else {
                val productName = stringResource(R.string.product_name)
                RecoveryBox(
                    stringResource(R.string.code_recovery_heading),
                    listOf(
                        stringResource(R.string.code_recovery_intro, productName),
                        stringResource(R.string.recovery_step_sign_in, productName),
                        stringResource(R.string.code_recovery_steps, productName),
                    ),
                )
            }
        }
    }

    if (editingName && editable) {
        DisplayNameDialog(
            current = entity.displayName,
            texts = texts,
            onDismiss = { editingName = false },
            onConfirm = { onRename(it); editingName = false },
        )
    }

    if (editingDomain && editable) {
        DomainDialog(
            current = entity.domain,
            onDismiss = { editingDomain = false },
            onConfirm = { input, download -> onSetDomain(input, download); editingDomain = false },
        )
    }

    // As on the passkey details (network-on-request §4.3).
    val tapHost = entity.domain
    if (askIconTap && tapHost != null) {
        IconTapDialog(
            host = tapHost,
            onDownload = { skip -> askIconTap = false; if (skip) onSkipIconTapConfirmation(); onRefreshIcon(true) },
            onDismiss = { askIconTap = false },
        )
    }

    explain?.let { state ->
        if (state.takesCountdown && countdownWords == null) {
            // The code stopped being a ghost while its explanation was open: never show a raw %1$s.
            LaunchedEffect(Unit) { explain = null }
        } else {
            val title = stringResource(state.title)
            val body = if (state.takesCountdown) stringResource(state.body, countdownWords!!) else stringResource(state.body)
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
 * Status pills, never action chips: every `onClick` is `onExplain(…)`, as on the passkey card. With a
 * key the level pill (`ofCode`), without it *Broken* (M37); then the algorithm pill (`ofAlgorithm`), as a
 * passkey's attestation pill; then the origin pill (`ofOrigin`, M44); a ghost adds *Deleted* (`ofCodeTrash`).
 */
@OptIn(ExperimentalLayoutApi::class)                                           // FlowRow
@Composable
private fun Pills(item: CodeItem, countdownWords: String?, onExplain: (PillExplanation) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (item.hasKey) {
            val level = PillExplanation.ofCode(item.entity.securityLevel)
            if (level == PillExplanation.CODE_SOFTWARE) {
                // insecure-build M6, T10: a key in software shows the crossed-out padlock in the error colour.
                Pill(level, error = false, onExplain, icon = R.drawable.ic_no_encryption, iconTint = MaterialTheme.colorScheme.error)
            } else {
                Pill(level, error = false, onExplain)
            }
        } else {
            Pill(PillExplanation.CODE_BROKEN, error = true, onExplain)
        }
        Pill(PillExplanation.ofAlgorithm(item.entity.algorithm), error = false, onExplain)
        val origin = shownOrigin(item.entity.channel, item.entity.imported)
        Pill(PillExplanation.ofOrigin(origin), error = false, onExplain, icon = origin.icon)
        if (countdownWords != null) Pill(PillExplanation.ofCodeTrash(item.hasKey), error = false, onExplain)
    }
}

/**
 * One pill: its title as the label, `code_pill_a11y` for TalkBack, error colours for *Broken*. [icon], if
 * set, leads the label, so the icon after the name is explained by the word next to it (M46); [iconTint], if
 * set, colours it (insecure-build T10), else it takes the chip's content colour.
 */
@Composable
private fun Pill(
    state: PillExplanation,
    error: Boolean,
    onExplain: (PillExplanation) -> Unit,
    @DrawableRes icon: Int? = null,
    iconTint: Color? = null,
) {
    val label = stringResource(state.title)
    val desc = stringResource(CODE_TEXTS.pillA11y, label)
    AssistChip(
        onClick = { onExplain(state) },
        label = { Text(label) },
        leadingIcon = icon?.let {
            {
                Icon(
                    painterResource(it),
                    contentDescription = null,
                    Modifier.size(AssistChipDefaults.IconSize),
                    tint = iconTint ?: LocalContentColor.current,
                )
            }
        },
        colors = if (error) {
            AssistChipDefaults.assistChipColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                labelColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        } else {
            AssistChipDefaults.assistChipColors()
        },
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .semantics(mergeDescendants = true) { contentDescription = desc },
    )
}

/**
 * The six properties of §10.3 as the passkey card's two-column table: one measured label width, so
 * every value starts at the same x. The domain row ends with the *Edit domain* button unless
 * [onEditDomain] is null (a ghost).
 */
@Composable
private fun PropertyTable(item: CodeItem, countdownWords: String?, onEditDomain: (() -> Unit)?) {
    val e = item.entity
    val dateFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    val rows = listOf(
        PropertyRow(stringResource(R.string.label_origin), stringResource(originDetail(e.channel, e.imported))),
        PropertyRow(stringResource(R.string.label_algorithm), stringResource(e.algorithm.labelRes)),
        PropertyRow(stringResource(R.string.label_digits), stringResource(R.string.code_digit_count, e.digits)),
        PropertyRow(stringResource(R.string.label_period), stringResource(R.string.code_period, e.periodSeconds)),
        PropertyRow(stringResource(CODE_TEXTS.labelCreated), dateFormat.format(Date(e.createdAt))),
        PropertyRow(
            stringResource(CODE_TEXTS.labelLastUsed),
            e.lastUsedAt?.let { dateFormat.format(Date(it)) } ?: stringResource(CODE_TEXTS.never),
        ),
        PropertyRow(stringResource(R.string.label_domain), e.domain ?: stringResource(R.string.domain_none), isDomain = true),
        PropertyRow(
            stringResource(CODE_TEXTS.labelScheduledDeletion),
            countdownWords ?: stringResource(CODE_TEXTS.scheduledDeletionNone),
        ),
    )
    val style = MaterialTheme.typography.bodySmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints {
        val widest = remember(rows, style, density) {
            with(density) { rows.maxOf { measurer.measure(it.label, style).size.width }.toDp() }
        }
        val labelWidth = minOf(widest, maxWidth / 2)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rows.forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        row.label,
                        Modifier.width(labelWidth),
                        style = style,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(row.value, Modifier.weight(1f), style = style)
                    if (row.isDomain && onEditDomain != null) {
                        IconButton(onClick = onEditDomain) {
                            Icon(Icons.Filled.Edit, stringResource(R.string.edit_domain))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Where copies of this code's key may exist (M47): a neutral information box, not an error, shown for
 * every code with a key (a broken code shows `RecoveryBox` instead, setup-settings-info-tabs M35). Collapsed whenever the screen opens; the header toggles it with the same
 * header as the *Recently deleted* section (expanded/collapsed for TalkBack), and a rotation keeps it.
 * One paragraph per sentence of [copiesSentences].
 */
@Composable
private fun CopiesBox(channel: TotpChannel, imported: Boolean) {
    val colors = MaterialTheme.colorScheme
    var expanded by rememberSaveable { mutableStateOf(false) }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.secondaryContainer, contentColor = colors.onSecondaryContainer),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            RecentlyDeletedHeader(
                stringResource(R.string.copies_title),
                expanded = expanded,
                toggles = true,
                onToggle = { expanded = !expanded },
            )
            if (expanded) {
                Column(
                    Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    copiesSentences(channel, imported).forEach {
                        val emphasized = it == R.string.copies_however
                        Text(
                            stringResource(it),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (emphasized) FontWeight.SemiBold else null,
                        )
                    }
                }
            }
        }
    }
}

/** One label/value row; [isDomain] marks the row that carries the *Edit domain* button. */
private data class PropertyRow(val label: String, val value: String, val isDomain: Boolean = false)
