package app.keltkey.ui

import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull

/**
 * The test tag of a row of the Codes list, main list or trash, that KeltKey may move TalkBack's focus to
 * (talkback-focus-after-prompt M14, T2, §5): a standard `Modifier.testTag`, without `testTagsAsResourceId`.
 * It sits on the node TalkBack focuses: a closed or destroyed row's clickable `Row`, or, while the row shows a code,
 * the clickable node of its [app.keltkey.ui.codes.CodeDisplay] (M19, §6.9).
 */
fun rowFocusTarget(id: String): String = "row:$id"

/** The test tag of the check screen's code while the card shows one: on the clickable node of its [app.keltkey.ui.codes.CodeDisplay] (talkback-focus-after-prompt T2, M19, §5, §6.9). */
const val CARD_FOCUS_TARGET = "card"

/** The test tag of the button inside the code card while it shows no code, *Show new code* after an expiry (talkback-focus-after-prompt M7, §5). */
const val CARD_BUTTON_FOCUS_TARGET = "card-button"

/** How [moveAccessibilityFocus] ended (talkback-focus-after-prompt §5). */
enum class FocusMove { MOVED, ALREADY_THERE, NOT_FOUND, REFUSED, UNAVAILABLE }

/** The extra in which Compose writes a node's semantics id (`SemanticsNode.id`'s KDoc). */
private const val SEMANTICS_ID_EXTRA = "androidx.compose.ui.semantics.id"

/**
 * Sets TalkBack's focus onto the node tagged [tag] in the composition of [root], a Compose root view
 * (talkback-focus-after-prompt M14, §5 steps 1–5, §5.1). Never clears first and never touches the input
 * focus. Main thread. A `RuntimeException` from Compose is not caught here; the caller catches it.
 */
fun moveAccessibilityFocus(root: View, tag: String): FocusMove {
    val owner = (root as? RootForTest)?.semanticsOwner ?: return FocusMove.UNAVAILABLE
    val provider = root.accessibilityNodeProvider ?: return FocusMove.UNAVAILABLE
    // The unmerged tree: the tag is read from the target's own node, which merges its descendants.
    val id = owner.getAllSemanticsNodes(mergingEnabled = false)
        .firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }?.id ?: return FocusMove.NOT_FOUND
    val info = provider.createAccessibilityNodeInfo(id) ?: return FocusMove.NOT_FOUND
    // The semantics id must be the node's virtual view id, which Compose does not promise (§5.1, step 3).
    provider.addExtraDataToAccessibilityNodeInfo(id, info, SEMANTICS_ID_EXTRA, null)
    if (info.extras.getInt(SEMANTICS_ID_EXTRA, -1) != id) return FocusMove.UNAVAILABLE
    if (info.isAccessibilityFocused) return FocusMove.ALREADY_THERE
    return if (provider.performAction(id, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)) FocusMove.MOVED else FocusMove.REFUSED
}
