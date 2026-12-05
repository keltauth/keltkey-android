package app.keltkey.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp

/** A list line of a text: a bullet "• " or a number with a period ("1. "), then the item's text. */
private val LIST_LINE = Regex("""^(•|[0-9]+\.)\s+(.*)$""")

/**
 * [text] with each line that starts with "• " or a number and a period ("1. ") drawn as a list item with a hanging
 * indent: the markers stand in a column as wide as the widest marker, so a wrapped line aligns under the item's
 * text, not under its marker. Other lines stay paragraphs of their own. TalkBack reads each item as one element, a
 * bullet item without its dot. A text without a list line is one plain [Text], as before.
 */
@Composable
fun ListText(text: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current) {
    val lines = text.split('\n')
    if (lines.none { LIST_LINE.matches(it) }) {
        Text(text, modifier, style = style)
        return
    }
    val measurer = rememberTextMeasurer()
    val markers = lines.mapNotNull { LIST_LINE.matchEntire(it)?.groupValues?.get(1) }
    val markerWidth = with(LocalDensity.current) {
        markers.maxOf { measurer.measure(it, style).size.width }.toDp()
    } + 6.dp
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (line in lines) {
            val item = LIST_LINE.matchEntire(line)
            if (item == null) {
                if (line.isNotEmpty()) Text(line, style = style)
                continue
            }
            val (marker, body) = item.destructured
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                val markerModifier = Modifier.width(markerWidth)
                Text(
                    marker,
                    if (marker == "•") markerModifier.clearAndSetSemantics {} else markerModifier,
                    style = style,
                )
                Text(body, Modifier.weight(1f), style = style)
            }
        }
    }
}
