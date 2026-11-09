package app.keltkey.ui.codes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.keltkey.R
import app.keltkey.totp.grouped
import app.keltkey.ui.credentials.HEADER_GAP

/** The digits of [code] separated by spaces, which `code_a11y` reads one by one (strongbox-self-test M16). */
fun spokenDigits(code: String): String = code.toList().joinToString(" ")

/**
 * A shown TOTP code (talkback-focus-after-prompt M19, T5, T8, §6.9): an opened row of the Codes list and the check
 * screen's card. The name in small type, the code in large type, the copy icon as a symbol only and the countdown
 * bar; one action, a tap or a TalkBack double-tap, which copies ([onCopy]) with the label `code_copy_a11y`.
 * TalkBack reads only the code, from a non-merging wrapper; no live region (M4). [focusTarget] is the test tag of
 * the early focus move (M14, T2). The caller holds the `Card` and its colours.
 */
@Composable
fun CodeDisplay(
    name: String,
    code: String,
    expiresAt: Long,
    periodMillis: Long,
    focusTarget: String,
    barColor: Color,
    onCopy: () -> Unit,
    /** Shown above the code and not read: the open ghost's warning (totp-codes §8.3); null on the check screen. */
    warning: String? = null,
    /** Before the name and the code: the row's icon (totp-codes M14); null on the check screen. */
    leading: (@Composable () -> Unit)? = null,
) {
    val spoken = stringResource(R.string.code_a11y, spokenDigits(code))
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .testTag(focusTarget)                                       // M14, T2, §5
                .clickable(onClickLabel = stringResource(R.string.code_copy_a11y), onClick = onCopy)
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Only the code, from this non-merging wrapper (T5); no live region (M4).
            Row(Modifier.weight(1f).semantics { contentDescription = spoken }, verticalAlignment = Alignment.Top) {
                if (leading != null) {
                    leading()
                    Spacer(Modifier.width(HEADER_GAP))
                }
                Column(Modifier.weight(1f).clearAndSetSemantics { }) {
                    Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (warning != null) Text(warning, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        grouped(code),
                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Monospace),
                        maxLines = 1,
                    )
                }
            }
            // A symbol only: the whole element copies (M11, M19); the box keeps the former button's size.
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_content_copy), contentDescription = null)
            }
        }
        CountdownBar(expiresAt, periodMillis, barColor)
    }
}
