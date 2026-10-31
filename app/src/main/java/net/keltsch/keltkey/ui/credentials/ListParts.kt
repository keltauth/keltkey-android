package net.keltsch.keltkey.ui.credentials

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import net.keltsch.keltkey.R
import net.keltsch.keltkey.totp.TotpAlgorithm

/**
 * The parts the passkey list and the Codes list share (totp-codes T18): the swipe wrapper, the
 * Recently deleted header, the swipe background, the search field and the (i) control. Each list
 * passes its own texts (T29); the state rules stay in `PasskeyActions.kt`.
 */

/** The dimming of a ghost row's header (passkey-trash M7); its `auto_delete` marker stays at full opacity. */
const val GHOST_ALPHA = 0.6f

/**
 * A list row's swipes (passkey-trash T10, T14, T22, M27, M28). No swipe springs back before it acts:
 * the swipe that opens the biometric prompt stays swiped out while the prompt is open and goes back to
 * rest only when the view model's *Delete now* mark for [id] ends without a deletion; every other
 * swipe's row slides out and stays dismissed until the list's next emission moves or removes it.
 * [content] is the row's card.
 */
@Composable
fun SwipeRow(
    state: PasskeyState,
    hasKey: Boolean,
    /** The row's entry id, fixed for this row (its `LazyColumn` key names it). */
    id: String,
    onAction: (PasskeyAction) -> Unit,
    awaitDeleteNowEnded: suspend (String) -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    val endToStart = swipeEndToStart(state)
    val startToEnd = swipeStartToEnd(state)
    val currentEndToStart by rememberUpdatedState(endToStart)
    val currentStartToEnd by rememberUpdatedState(startToEnd)
    val currentOnAction by rememberUpdatedState(onAction)
    val currentHasKey by rememberUpdatedState(hasKey)
    val currentAwaitDeleteNowEnded by rememberUpdatedState(awaitDeleteNowEnded)
    // `remember`, not `rememberSwipeToDismissBoxState()` (a `rememberSaveable`): the LazyColumn keeps a
    // removed key's saved state until the next onSaveInstanceState, so a dismissed state would come back
    // with the key — a restored row already dismissed, firing its action again, and the entry would
    // flap between the two parts (T22). Each (id, part) item starts settled and owns its state alone.
    val threshold = SwipeToDismissBoxDefaults.positionalThreshold
    val swipe = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, threshold) }
    val dispatch = remember { SwipeDispatch() }
    val scope = rememberCoroutineScope()

    SwipeToDismissBox(
        state = swipe,
        backgroundContent = { SwipeBackground(swipe.dismissDirection, endToStart, startToEnd) },
        enableDismissFromStartToEnd = startToEnd != null,
        // End-to-start is enabled for every state (M3), so it and gesturesEnabled keep their default `true`.
        onDismiss = { value ->
            val action = when (value) {
                SwipeToDismissBoxValue.EndToStart -> currentEndToStart
                SwipeToDismissBoxValue.StartToEnd -> currentStartToEnd
                SwipeToDismissBoxValue.Settled -> null
            }
            // Called once the row has settled off-screen (T14). No swipe springs back before it acts. The
            // swipe that opens the prompt stays out, red with `delete_forever`, while the prompt is open:
            // `MainActivity` marks the entry in the view model before it opens the prompt, and the row
            // waits for that mark to end (M28, T23). A confirmed deletion keeps the mark until the entry
            // is gone, so the row leaves with it; any other end (cancel, error, lockout, the activity
            // stopped or destroyed) clears it and the row goes back to rest. A mark that never started — a
            // second prompt refused — ends at once, so the row cannot stay out. Every other swipe acts at
            // once and its row stays dismissed until its Room emission moves it to the other section (a
            // new key, settled, T21) or removes it. `dispatch`: a repeated call for the same dismissal
            // does nothing (T22).
            when {
                action == null -> scope.launch { swipe.reset() }
                !dispatch.claim() -> Unit
                swipeHeldDuringPrompt(action, currentHasKey) -> {
                    currentOnAction(action)
                    scope.launch {
                        try {
                            currentAwaitDeleteNowEnded(id)
                            swipe.reset()
                        } finally {
                            dispatch.release()
                        }
                    }
                }
                else -> currentOnAction(action)
            }
        },
        content = content,
    )
}

/** "Recently deleted (N)" ([text]), one TalkBack heading; toggles unless a search forces it open (M22, M23, T18). */
@Composable
fun RecentlyDeletedHeader(text: String, expanded: Boolean, toggles: Boolean, onToggle: () -> Unit) {
    val stateWords = stringResource(if (expanded) R.string.section_expanded else R.string.section_collapsed)
    val clickLabel = stringResource(if (expanded) R.string.section_hide else R.string.section_show)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(if (toggles) Modifier.clickable(onClickLabel = clickLabel, onClick = onToggle) else Modifier)
            .semantics(mergeDescendants = true) { heading(); if (toggles) stateDescription = stateWords }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
        if (toggles) Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null)
    }
}

/**
 * Always visible, single line; filters from the first character, IME Search only hides the keyboard.
 * [onFocused] runs when the text field gains focus (the Codes list closes its open row, §8.2).
 */
@Composable
fun ListSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    clearText: String,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.onFocusChanged { if (it.isFocused) onFocused() },
        singleLine = true,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Clear, contentDescription = clearText)
                }
            }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
    )
}

/**
 * The (i) control of both list top bars (totp-codes T23, M27): the Info button as before while no hash
 * algorithm has StrongBox stopped; otherwise the same button opens a menu with *Info* and one *Try
 * StrongBox again for ‹algorithm›* item per stopped algorithm, in [stopped]'s order.
 */
@Composable
fun InfoAction(stopped: List<TotpAlgorithm>, onOpenInfo: () -> Unit, onTryStrongBox: (TotpAlgorithm) -> Unit) {
    val info = stringResource(R.string.info_title)
    if (stopped.isEmpty()) {
        IconButton(onClick = onOpenInfo) {
            Icon(Icons.Filled.Info, contentDescription = info)
        }
    } else {
        var menuOpen by remember { mutableStateOf(false) }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Filled.Info, contentDescription = info)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(text = { Text(info) }, onClick = { menuOpen = false; onOpenInfo() })
                stopped.forEach { alg ->
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.try_strongbox_again, stringResource(alg.labelRes))) },
                        onClick = { menuOpen = false; onTryStrongBox(alg) },
                    )
                }
            }
        }
    }
}

/** The words of a custom action; the same strings as the card's top-bar actions (T20), from [texts]. */
@StringRes
fun lookLabel(look: ButtonLook, texts: EntryTexts): Int = when (look) {
    ButtonLook.DELETE -> texts.delete
    ButtonLook.RESTORE -> texts.restore
    ButtonLook.DELETE_NOW -> texts.deleteNow
}

/** Drawn only for an enabled direction while dragging; the custom actions carry the words. */
@Composable
private fun RowScope.SwipeBackground(direction: SwipeToDismissBoxValue, endToStart: PasskeyAction?, startToEnd: PasskeyAction?) {
    val action = when (direction) {
        SwipeToDismissBoxValue.EndToStart -> endToStart
        SwipeToDismissBoxValue.StartToEnd -> startToEnd
        SwipeToDismissBoxValue.Settled -> null
    } ?: return
    val restore = action == PasskeyAction.RESTORE
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxSize().clip(CardDefaults.shape)
            .background(if (restore) scheme.secondaryContainer else scheme.errorContainer)
            .padding(horizontal = 20.dp),
        contentAlignment = if (direction == SwipeToDismissBoxValue.EndToStart) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Icon(
            when (action) {
                PasskeyAction.MOVE_TO_TRASH -> rememberVectorPainter(Icons.Filled.Delete)
                PasskeyAction.DELETE_FOR_GOOD -> painterResource(R.drawable.ic_delete_forever)
                PasskeyAction.RESTORE -> painterResource(R.drawable.ic_restore_from_trash)
            },
            contentDescription = null,                                   // the custom actions carry the words
            tint = if (restore) scheme.onSecondaryContainer else scheme.onErrorContainer,
        )
    }
}
