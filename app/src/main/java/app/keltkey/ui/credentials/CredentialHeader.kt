package app.keltkey.ui.credentials

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.takeOrElse
import app.keltkey.R
import app.keltkey.data.displayUser
import app.keltkey.data.isAttested

/** 108/72: the adaptive-icon canvas over the mask viewport — the disc of design/logo.svg (r = 36 of 108). */
private const val FOREGROUND_SCALE = 108f / 72f

/** Gap between the icon column and the text, reused as the detail card's content indent (R4.7). */
val HEADER_GAP = 12.dp

/**
 * The KeltKey icon on the launcher icon's background disc: white, red in the insecure build
 * (insecure-build M20). Composed from the same two resources the launcher icon uses (design §5), so the
 * in-app colour can never drift from the launcher background.
 */
@Composable
fun KeltKeyIconChip(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(colorResource(R.color.ic_launcher_background)),
        contentAlignment = Alignment.Center,
    ) {
        // Decorative: the row announces the site and the account (R2.10).
        Image(
            painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.requiredSize(size * FOREGROUND_SCALE), // size() would be clamped to `size`
        )
    }
}

/**
 * How much smaller the dark-theme disc's radius is than the icon's half-size: a round favicon that
 * exactly fills the square then hides the disc's anti-aliased rim instead of showing a light hairline.
 */
private val DISC_INSET = 0.5.dp

/**
 * The stored favicon at the full chip size, drawn unclipped, or the KeltKey chip itself when there
 * is none (favicon-display-name D14). The favicon's own transparency decides its shape; non-square
 * icons are fitted and centred, never stretched. Decorative.
 *
 * Light theme: no disc — the icon sits directly on the card, which is already light (a disc in the
 * card's colour would be invisible anyway). Dark theme: a disc in the text's foreground colour sits
 * behind it, so dark icons stay visible; a square icon hides it, an odd shape may reach past it.
 * Same dark/light signal as KeltKeyTheme.
 */
@Composable
fun CredentialIconChip(icon: ImageBitmap?, size: Dp, modifier: Modifier = Modifier) {
    if (icon == null) return KeltKeyIconChip(size, modifier)
    // The card's text colour (Card sets LocalContentColor to onSurface), so the disc matches the name.
    val disc = if (isSystemInDarkTheme()) LocalContentColor.current else null
    Image(
        icon,
        contentDescription = null,
        modifier = modifier
            .size(size)
            .then(
                if (disc == null) Modifier
                else Modifier.drawBehind {
                    drawCircle(disc, radius = this.size.minDimension / 2 - DISC_INSET.toPx())
                },
            ),
        contentScale = ContentScale.Fit,
        filterQuality = FilterQuality.Medium,
    )
}

/** Width of the icon column = the two header lines' combined height, at the current font scale. */
@Composable
fun headerIconSize(): Dp {
    val type = MaterialTheme.typography
    return with(LocalDensity.current) {
        type.titleMedium.lineHeight.takeOrElse { type.titleMedium.fontSize * 1.2f }.toDp() +
            type.bodyMedium.lineHeight.takeOrElse { type.bodyMedium.fontSize * 1.2f }.toDp()
    }
}

/** What the top line looks like: the name's style. */
private data class NameCue(val nameStyle: TextStyle)

/**
 * The single place for the broken state's presentation on the **name line** (M9, D21).
 * Its sibling for the chip is [BrokenChipOverlay], in this same file: broken presentation
 * lives in these two functions (favicon-manual-refresh M9, M10, T12).
 *
 * To flip to the `❌` variant (M9 says the maintainer may): delete the `textDecoration`
 * line and draw a `broken_marker` text after the name in [EntryHeader]. That is no longer the
 * only broken-state edit in the codebase: the chip's cue is [BrokenChipOverlay]'s. The attested
 * passkey's `verified` icon is drawn by [EntryHeader] itself (totp-codes §8.4, M43).
 */
@Composable
private fun brokenCue(base: TextStyle, broken: Boolean): NameCue = NameCue(
    nameStyle = if (broken) base.copy(textDecoration = TextDecoration.LineThrough) else base,
)

/** The prohibition sign's stroke, as a fraction of the chip: ≈4.4 dp at a 44 dp chip. */
private const val BROKEN_STROKE = 0.10f

/** cos 45° = sin 45°: the diagonal bar's half-length along each axis. */
private const val DIAGONAL = 0.7071f

/**
 * The broken passkey's prohibition sign (M8, M10): a ring and a diagonal bar over the chip, in the
 * scheme's error colour, so it is louder than the name's strike-through — which the maintainer
 * called "not very loud" — and tone-correct in both themes (R4.6).
 *
 * Driven by `!item.hasKey`, so it appears in the list row **and** in the detail header. Decorative
 * and non-interactive: it only draws, so the list row's own click still opens the detail screen
 * (R4.5), and "broken" is announced once, by `nameA11y` (§7.6).
 */
@Composable
private fun BrokenChipOverlay(chip: Dp, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.error
    Canvas(modifier.size(chip)) {
        val stroke = size.minDimension * BROKEN_STROKE
        val centre = Offset(size.width / 2, size.height / 2)
        val radius = size.minDimension / 2 - stroke / 2
        drawCircle(ink, radius = radius, center = centre, style = Stroke(stroke))
        val d = radius * DIAGONAL
        drawLine(
            ink,
            // top-left to bottom-right (Canvas coordinates; the sign is layout-direction independent)
            Offset(centre.x - d, centre.y - d),
            Offset(centre.x + d, centre.y + d),
            strokeWidth = stroke,
        )
    }
}

/**
 * Words for the two visual cues; null when the plain name already says everything. The broken word
 * comes from [texts] (T29); the attested variants stay passkey keys, because a code is never attested.
 */
@Composable
private fun nameA11y(name: String, attested: Boolean, broken: Boolean, texts: EntryTexts): String? = when {
    attested && broken -> stringResource(R.string.name_broken_attested_a11y, name)  // "<name>, attested, broken"
    broken -> stringResource(texts.nameBrokenA11y, name)                            // "<name>, broken"
    attested -> stringResource(R.string.name_marker_a11y, name)                     // "<name>, attested"
    else -> null                                                                    // no override needed
}

/**
 * The header's trailing control (favicon-display-name T6): list rows have none — the whole row is
 * the touch target — and the detail header has a pencil.
 */
sealed interface HeaderTrailing {
    data object None : HeaderTrailing

    class Edit(val onClick: () -> Unit) : HeaderTrailing
}

/**
 * What the header's icon slot is, per host (favicon-manual-refresh T7; the HeaderTrailing precedent,
 * favicon-display-name T6): list rows show the plain chip, the detail header of a healthy passkey
 * makes it the manual-refresh control. A broken passkey's detail header passes [None] — it has no
 * refresh affordance at all (M8). The broken *overlay* is not expressed here: it is data-driven and
 * appears in both hosts (M10, §7.4).
 */
sealed interface IconAction {
    data object None : IconAction

    class Refresh(val refreshing: Boolean, val onClick: () -> Unit) : IconAction
}

/** The Material minimum touch target. The chip is just under it at the default font scale (§13). */
private val MIN_TOUCH = 48.dp

/**
 * The header's icon column. A list row keeps the chip's own size; the detail header of a healthy
 * passkey widens it to the touch minimum, because there the chip is a button (R1.4). It never
 * shrinks the chip: at large font scales `headerIconSize()` is already the larger value.
 *
 * The detail card's content indent uses this same function (R5.3), so the pills and the property
 * table stay aligned with the header's text. That is why the number is explicit here rather than
 * left to `minimumInteractiveComponentSize()`, which would express it only through
 * `LocalMinimumInteractiveComponentSize` and would centre the chip inside the enforced size (T8).
 */
@Composable
fun headerIconColumnWidth(action: IconAction): Dp =
    if (action is IconAction.Refresh) maxOf(headerIconSize(), MIN_TOUCH) else headerIconSize()

/** The refresh badge's diameter: proportional to the chip, never below the ~16 dp the maintainer named. */
private const val BADGE_SCALE = 0.36f
private val BADGE_MIN = 16.dp
private const val GLYPH_SCALE = 0.8f

/**
 * The avatar-edit idiom (M3): a small refresh glyph at the chip's bottom-end corner, on a disc in the
 * card's own container colour, so it reads over a light favicon, a dark one and the KeltKey chip
 * alike. Decorative — the chip's own node carries the description (§7.6).
 */
@Composable
private fun RefreshBadge(chip: Dp, modifier: Modifier = Modifier) {
    val badge = maxOf(BADGE_MIN, chip * BADGE_SCALE)
    Box(
        modifier
            .size(badge)
            .clip(CircleShape)
            .background(CardDefaults.cardColors().containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Refresh, contentDescription = null, Modifier.size(badge * GLYPH_SCALE))
    }
}

/**
 * [broken] is the same signal the name line uses (`!hasKey`); [texts] gives the refresh words (T29).
 * Also the icon column of an open code row (totp-codes §8.3).
 */
@Composable
internal fun HeaderIcon(icon: ImageBitmap?, broken: Boolean, action: IconAction, texts: EntryTexts) {
    val size = headerIconSize()
    val refresh = action as? IconAction.Refresh                 // bound once; null for a list row
    val busy = refresh?.refreshing == true
    val desc = refresh?.let {
        stringResource(if (it.refreshing) texts.refreshIconBusy else texts.refreshIcon)
    }
    Box(
        Modifier
            .size(headerIconColumnWidth(action))
            .then(
                if (refresh == null || desc == null) Modifier
                else Modifier
                    // Disabled while in flight: the spinner is the "ignore further taps" state (M4).
                    .clickable(enabled = !refresh.refreshing, role = Role.Button, onClick = refresh.onClick)
                    .semantics(mergeDescendants = true) { contentDescription = desc },
            ),
        // TopStart, not Center: the 48 dp column is wider and taller than the 44 dp chip, and
        // centring it would draw the chip ~2 dp down and ~2 dp in from where it sits today. The
        // extra pointer area therefore extends past the chip's end and bottom edges only (§7.2).
        contentAlignment = Alignment.TopStart,
    ) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            if (busy) {
                // Replaces the chip's content for the duration of the fetch (M4).
                CircularProgressIndicator(Modifier.size(size))
            } else {
                CredentialIconChip(icon, size)                  // unchanged: full size, unclipped (G1d-D19)
                // Data-driven, both hosts (M10, §7.4).
                if (broken) BrokenChipOverlay(size)
                else if (refresh != null) RefreshBadge(size, Modifier.align(Alignment.BottomEnd))
            }
        }
    }
}

/** A code's origin icon after the name; [spoken] gives it [label] as its TalkBack text, else it is decorative. */
class OriginMarker(@param:DrawableRes val icon: Int, val label: String, val spoken: Boolean)

/**
 * A code's creation stamp when it is a duplicate (same name and username), drawn italic and never struck through: at the end of the
 * username line (a list row, so the row stays two lines), or with [ownLine] on a line of its own below the
 * username (the details card). It belongs to the username: it tells apart two codes of one account. TalkBack reads [spoken] instead of [text].
 */
class EntryStamp(val text: String, val spoken: String, val ownLine: Boolean)

/**
 * What the shared header shows (totp-codes §8.4, T19). [user] arrives with its fallback already
 * applied; [origin] (a code's origin icon, M3, M44) follows the name; [stamp] is placed as [EntryStamp] says.
 */
class EntryHeaderData(
    val name: String,
    val stamp: EntryStamp?,
    val origin: OriginMarker?,
    val user: String,
    val icon: ImageBitmap?,
    val broken: Boolean,
    val attested: Boolean,
)

/**
 * The two-line passkey block: site icon · stored display name (struck through when broken) + `verified` icon /
 * username · trailing control. The list row and the detail header both use it (M4); it maps the
 * passkey onto [EntryHeader] with [PASSKEY_TEXTS], so it renders and reads exactly as before (T19).
 */
@Composable
fun CredentialHeader(
    item: CredentialItem,
    trailing: HeaderTrailing,
    iconAction: IconAction,
    modifier: Modifier = Modifier,
) {
    val entity = item.entity
    val data = EntryHeaderData(
        name = entity.displayName,                          // stored (favicon-display-name D4)
        stamp = null,
        origin = null,
        user = entity.displayUser(stringResource(PASSKEY_TEXTS.unnamedAccount)),
        icon = item.icon,
        broken = !item.hasKey,                              // the same signal the list already computes
        attested = entity.attestation.isAttested,           // §7
    )
    EntryHeader(data, PASSKEY_TEXTS, trailing, iconAction, modifier)
}

/**
 * The two-line block of either kind of entry (totp-codes T19, §8.4): icon · name (struck through when
 * broken) + `verified` icon when attested, origin icon / username, italic stamp at its end · trailing control. [texts] supplies the broken name's
 * TalkBack words, the pencil's and the refresh button's descriptions (T29). TalkBack reads a list row
 * as one element, with the broken word from `nameA11y`.
 */
@Composable
fun EntryHeader(
    data: EntryHeaderData,
    texts: EntryTexts,
    trailing: HeaderTrailing,
    iconAction: IconAction,
    modifier: Modifier = Modifier,
) {
    val cue = brokenCue(MaterialTheme.typography.titleMedium, data.broken)                  // §8.5 — the one place for the name line (the chip's cue is BrokenChipOverlay, T12)
    val nameForA11y = nameA11y(data.name, data.attested, data.broken, texts)               // §8.5 — words, never a style

    // The icons after the name scale with the name line's font, as the emoji did (§8.4).
    val nameIconSize = with(LocalDensity.current) { MaterialTheme.typography.titleMedium.fontSize.toDp() }

    Row(modifier, verticalAlignment = Alignment.Top) {
        HeaderIcon(data.icon, data.broken, iconAction, texts)
        Spacer(Modifier.width(HEADER_GAP))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    // Not a merge boundary: merges into the row (passkey-trash §8.1), so a list row stays one
                    // TalkBack element. Shrinks before the origin icon does.
                    modifier = Modifier.weight(1f, fill = false).then(
                        if (nameForA11y != null) Modifier.clearAndSetSemantics {
                            contentDescription = nameForA11y       // "<name>, attested", "<name>, broken", or both
                        } else Modifier,
                    ),
                ) {
                    Text(
                        data.name,
                        Modifier.weight(1f, fill = false),      // shrinks before the icon does
                        style = cue.nameStyle,                  // LineThrough iff broken
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (data.attested) {
                        Spacer(Modifier.width(4.dp))
                        // Decorative: inside the node nameA11y sets, which says "attested" in words (M43).
                        Icon(
                            painterResource(R.drawable.ic_verified),
                            contentDescription = null,
                            modifier = Modifier.size(nameIconSize),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                data.origin?.let { origin ->
                    Spacer(Modifier.width(4.dp))
                    // Outside the name's node: a broken row reads "<name>, broken", then the origin (M44).
                    Icon(
                        painterResource(origin.icon),
                        contentDescription = if (origin.spoken) origin.label else null,
                        modifier = Modifier.size(nameIconSize),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val stamp = data.stamp
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    data.user,
                    Modifier.weight(1f),                        // shrinks before the stamp, which stays flush with the end
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (stamp != null && !stamp.ownLine) {
                    Spacer(Modifier.width(8.dp))
                    StampText(stamp)
                }
            }
            if (stamp != null && stamp.ownLine) StampText(stamp)
        }
        when (trailing) {
            HeaderTrailing.None -> Unit
            // IconButton gives the 48 dp target.
            is HeaderTrailing.Edit -> IconButton(trailing.onClick, Modifier.align(Alignment.CenterVertically)) {
                Icon(Icons.Filled.Edit, stringResource(texts.editName))
            }
        }
    }
}

@Composable
private fun StampText(stamp: EntryStamp) {
    Text(
        stamp.text,
        Modifier.clearAndSetSemantics { contentDescription = stamp.spoken },
        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),  // never struck
        maxLines = 1,
    )
}
