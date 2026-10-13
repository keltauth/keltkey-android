package net.keltsch.keltkey.ui.credentials

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.takeOrElse
import net.keltsch.keltkey.R
import net.keltsch.keltkey.data.displayUser
import net.keltsch.keltkey.data.isAttested

/** 108/72: the adaptive-icon canvas over the mask viewport — the disc of design/logo.svg (r = 36 of 108). */
private const val FOREGROUND_SCALE = 108f / 72f

/** Gap between the icon column and the text, reused as the detail card's content indent (R4.7). */
val HEADER_GAP = 12.dp

/**
 * The KeltKey icon on its white disc, composed from the same two resources the launcher icon uses
 * (design §5), so the in-app white can never drift from the launcher background.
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

/** What the top line looks like: the name's style, plus the markers appended after it. */
private data class NameCue(val nameStyle: TextStyle, val markers: List<String>)

/**
 * THE single place where the broken state's presentation is expressed (M9, D21).
 *
 * To flip to the `❌` variant (M9 says the maintainer may): delete the `textDecoration`
 * line and uncomment the `broken` marker line. Nothing else in the codebase changes.
 */
@Composable
private fun brokenCue(base: TextStyle, broken: Boolean, attested: Boolean): NameCue = NameCue(
    nameStyle = if (broken) base.copy(textDecoration = TextDecoration.LineThrough) else base,
    markers = buildList {
        if (attested) add(stringResource(R.string.attestation_marker))
        // `❌` variant: if (broken) add(stringResource(R.string.broken_marker))
    },
)

/** Words for the two visual cues; null when the plain name already says everything. */
@Composable
private fun nameA11y(name: String, attested: Boolean, broken: Boolean): String? = when {
    attested && broken -> stringResource(R.string.name_broken_attested_a11y, name)  // "<name>, attested, broken"
    broken -> stringResource(R.string.name_broken_a11y, name)                       // "<name>, broken"
    attested -> stringResource(R.string.name_marker_a11y, name)                     // "<name>, attested"
    else -> null                                                                    // no override needed
}

/** The header's one trailing control (favicon-display-name T6): list rows a chevron, the detail header a pencil. */
sealed interface HeaderTrailing {
    data object Chevron : HeaderTrailing

    class Edit(val onClick: () -> Unit) : HeaderTrailing
}

/**
 * The two-line passkey block: site icon · stored display name (struck through when broken) + marker /
 * username · trailing control. The only copy — the list row and the detail header both use it (M4).
 */
@Composable
fun CredentialHeader(item: CredentialItem, trailing: HeaderTrailing, modifier: Modifier = Modifier) {
    val entity = item.entity
    val name = entity.displayName                           // stored (favicon-display-name D4)
    val attested = entity.attestation.isAttested            // §7
    val broken = !item.hasKey                               // the same signal the list already computes
    val cue = brokenCue(MaterialTheme.typography.titleMedium, broken, attested)   // §8.5 — the one place
    val nameForA11y = nameA11y(name, attested, broken)      // §8.5 — words, never a style

    Row(modifier, verticalAlignment = Alignment.Top) {
        CredentialIconChip(item.icon, headerIconSize())
        Spacer(Modifier.width(HEADER_GAP))
        Column(Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = if (nameForA11y != null) Modifier.semantics(mergeDescendants = true) {
                    contentDescription = nameForA11y       // "<name>, attested", "<name>, broken", or both
                } else Modifier,
            ) {
                Text(
                    name,
                    Modifier.weight(1f, fill = false),      // shrinks before the marker does
                    style = cue.nameStyle,                  // LineThrough iff broken
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                cue.markers.forEach { marker ->
                    Spacer(Modifier.width(4.dp))
                    Text(marker, style = MaterialTheme.typography.titleMedium)   // never struck (D22)
                }
            }
            Text(
                entity.displayUser(stringResource(R.string.unnamed_account)),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        when (trailing) {
            HeaderTrailing.Chevron -> Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.open_details),
                modifier = Modifier.align(Alignment.CenterVertically),
            )
            // Same slot as the chevron (favicon-display-name D5); IconButton gives the 48 dp target.
            is HeaderTrailing.Edit -> IconButton(trailing.onClick, Modifier.align(Alignment.CenterVertically)) {
                Icon(Icons.Filled.Edit, stringResource(R.string.edit_name))
            }
        }
    }
}
