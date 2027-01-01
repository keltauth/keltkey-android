package app.keltkey.ui.codes

import android.content.ActivityNotFoundException
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import app.keltkey.R
import app.keltkey.data.TotpChannel
import app.keltkey.data.TotpEntity
import app.keltkey.ui.credentials.PasskeyAction
import app.keltkey.ui.credentials.listCollator
import app.keltkey.ui.credentials.trashHeaderToggles
import app.keltkey.ui.credentials.trashSectionExpanded

/**
 * The Codes area (totp-codes §7.1, §8, §10.3): the Codes list, the management screen of the selected
 * code, the camera, text, check, result and import screens. No navigation library, as `CredentialsRoute`: the
 * state-driven composition shows one [CodesScreen] at a time; the selected id is kept here (G1). The
 * search text and the trash expansion come from `MainActivity` (M13, T13), the open row from
 * `CodesViewModel` (§8.2), the pending entry, the check state and the received result from [addVm] (§7).
 * [CodesScreen.CHECK] shows only while [AddCodeViewModel.pending] is set, also for a link code
 * (strongbox-self-test §7.2), and [CodesScreen.RESULT] only
 * while [AddCodeViewModel.received] is set, and [CodesScreen.IMPORT] only while [AddCodeViewModel.importState] is
 * set (import-confirmation T1), so after a save, a discard or a process restore they fall back to the list. After a save its jump check ([registerSavedRowJump]) brings the new row in view
 * (saved-code-in-view T1, T2). The photo picker is registered here (T31). "+" goes by [plusTarget], *Use camera instead* by [useCameraTarget], with the
 * camera permission state `MainActivity` computes at each tap ([checkCamera], M35, T21).
 */
@Composable
fun CodesRoute(
    items: List<CodeItem>?,
    now: Long,
    query: String,
    onQueryChange: (String) -> Unit,
    trashExpanded: Boolean,
    onToggleTrash: () -> Unit,
    onAction: (CodeItem, PasskeyAction) -> Unit,
    /** The one open row of the Codes list (M14), or null. */
    open: OpenRow?,
    /** A tap on a row (§8.2); the row has claimed the tap already. */
    onTap: (CodeItem) -> Unit,
    /** A click of the open row that shows a code: copies it (§9, talkback-focus-after-prompt M11). */
    onCopy: (OpenRow.Code) -> Unit,
    onClaimTap: () -> Unit,
    onGestureEnded: (tap: Boolean) -> Unit,
    onExpired: (OpenRow) -> Unit,
    /** Closes the open row: focusing the search field (§8.2). */
    onCloseOpen: () -> Unit,
    /** The Codes list leaves the composition (§8.2); `MainActivity` ignores a configuration change. */
    onLeave: () -> Unit,
    /** Whether the text screen is shown; `MainActivity` ignores the report of a configuration change (build-warnings M17). */
    onTextScreen: (open: Boolean) -> Unit,
    /** Runs the block once the window is secure and a frame is committed (secure-window-on-leave T4). */
    onSecureFrame: (() -> Unit) -> Unit,
    /** Returns once the entry's *Delete now* is no longer in progress (G1f-M28). */
    awaitDeleteNowEnded: suspend (String) -> Unit,
    /** TalkBack's touch exploration is on and KeltKey's window has the focus: the countdown tones may play (strongbox-self-test T19). */
    tonesOn: Boolean,
    onRename: (TotpEntity, String) -> Unit,
    onSetDomain: (TotpEntity, String, Boolean) -> Unit,
    onRefreshIcon: (TotpEntity, confirmed: Boolean) -> Unit,
    refreshing: Set<String>,
    /** *Confirm before downloading a site icon* and its turning off by the ticked box (network-on-request M3, §4.3). */
    confirmIconTaps: Boolean,
    onSkipIconTapConfirmation: () -> Unit,
    onOpenInfo: () -> Unit,
    addVm: AddCodeViewModel,
    /**
     * The check screen's prompt for the current key (§7.6); `MainActivity` runs it under its one-prompt guard.
     * `auto` is true for the automatic prompt. After every check prompt, the focus moves to the code
     * card (talkback-focus-after-prompt §6.2).
     */
    onCheckPrompt: (auto: Boolean) -> Unit,
    /**
     * *Import N codes* on the import screen: `MainActivity` runs the one prompt for the whole export under its
     * one-prompt guard (import-confirmation T2, §5.4).
     */
    onImportPrompt: () -> Unit,
    /** A tap on the check screen's code copies it (§9, talkback-focus-after-prompt M19). */
    onCopyCheck: (ShownCode) -> Unit,
    /** The camera permission state, as last computed by `MainActivity` (T21). */
    cameraPermission: CameraPermission,
    /** Computes the camera permission state now, and returns it (at each "+" and *Use camera instead*). */
    checkCamera: () -> CameraPermission,
    /** Just before each permission request (T21). */
    onCameraRequesting: () -> Unit,
    onOpenCameraSettings: () -> Unit,
    /** The "turned off" card of the list (setup-settings-info-tabs §4). */
    offCard: @Composable () -> Unit,
    navigationBar: @Composable () -> Unit,
    /**
     * Registers the jump check for a saved row while this route is composed, and null when it leaves
     * (saved-code-in-view T1); `MainActivity` calls it right after the frame that laid out the list with the row.
     */
    registerSavedRowJump: (((String) -> SavedJump)?) -> Unit,
    /**
     * The main views' shared Snackbar state (network-on-request T19): drawn by the Codes list only; the
     * add, check, result and import screens draw the route's own state.
     */
    snackbarHostState: SnackbarHostState,
) {
    val listState = rememberLazyListState()
    val unnamed = stringResource(R.string.code_unnamed)
    val locale = LocalConfiguration.current.locales[0]
    val collator = remember(locale) { listCollator(locale) }
    val sorted = remember(items, unnamed, collator) { items?.let { sortCodes(it, unnamed, collator) } }
    val stamps = remember(sorted, unnamed, collator) { duplicateStamps(sorted.orEmpty(), unnamed, collator) }
    val sections = remember(sorted, query) { codeSections(sorted.orEmpty(), query) }
    val scope = rememberCoroutineScope()
    var screen by rememberSaveable { mutableStateOf(CodesScreen.LIST) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = items?.firstOrNull { it.entity.id == selectedId }

    // As CredentialsRoute's: the shown code vanishes when it is deleted for good (Delete on a broken
    // code, Delete now) or purged; moving to the trash and restoring keep the row. A vanished Keystore
    // key is not one of them: the row stays with hasKey = false and the screen re-renders as broken.
    LaunchedEffect(items, selectedId) {
        if (selectedId != null && items != null && selected == null) {
            selectedId = null
            screen = CodesScreen.LIST
        }
    }
    val shown = selected?.takeIf { screen == CodesScreen.DETAIL }
    // build-warnings M17: the text screen's window is secure while it is shown.
    val textShown = screen == CodesScreen.TEXT && shown == null
    DisposableEffect(textShown) {
        onTextScreen(textShown)
        onDispose { onTextScreen(false) }
    }
    // Secure first, then the text screen; dropped if the screen changed meanwhile (secure-window-on-leave T4).
    val switchToText = {
        val from = screen
        onSecureFrame {
            if (screen == from) screen = CodesScreen.TEXT else if (screen != CodesScreen.TEXT) onTextScreen(false)
        }
    }
    BackHandler(enabled = shown != null) { screen = CodesScreen.LIST; selectedId = null }

    val pending by addVm.pending.collectAsStateWithLifecycle()
    val check by addVm.check.collectAsStateWithLifecycle()
    val scan by addVm.scan.collectAsStateWithLifecycle()
    val received by addVm.received.collectAsStateWithLifecycle()
    val importState by addVm.importState.collectAsStateWithLifecycle()
    val addBusy by addVm.busy.collectAsStateWithLifecycle()
    val addError by addVm.error.collectAsStateWithLifecycle()
    // The add, check, result and import screens' own state (network-on-request §3.4); the list draws the shared one.
    val addSnackbarHostState = remember { SnackbarHostState() }
    val addMessages = remember { mutableListOf<Job>() }
    val resources = LocalResources.current
    // A Codes message goes to the state of the screen shown when it is posted; nothing dismisses another
    // Snackbar, so on the list it queues with the icon Snackbar as Material queues them (§3.4).
    val showMessage: (String) -> Unit = { text ->
        if (screen in ADD_SCREENS) {
            addMessages += scope.launch { addSnackbarHostState.showSnackbar(text, duration = SnackbarDuration.Long) }
        } else {
            scope.launch { snackbarHostState.showSnackbar(text, duration = SnackbarDuration.Long) }
        }
    }
    // Leaving the add screens cancels their messages, so none waits, undrawn, in a state no screen shows.
    LaunchedEffect(screen in ADD_SCREENS) {
        if (screen !in ADD_SCREENS) {
            addMessages.forEach { it.cancel() }
            addMessages.clear()
        }
    }
    // One effect derives the add screen from both states, whatever the order in which they arrive: a
    // pending entry opens the check screen, an export's import state the import screen (import-confirmation
    // §5.2), a received result the result screen; without them, they fall back to the list (§7.1). A link code
    // opens the check screen like a scanned one (strongbox-self-test §7.2).
    LaunchedEffect(screen, pending, importState, received) {
        when {
            pending != null -> if (screen != CodesScreen.CHECK) { screen = CodesScreen.CHECK; selectedId = null }
            importState != null -> if (screen != CodesScreen.IMPORT) { screen = CodesScreen.IMPORT; selectedId = null }
            received != null -> if (screen != CodesScreen.RESULT) { screen = CodesScreen.RESULT; selectedId = null }
            screen == CodesScreen.CHECK || screen == CodesScreen.RESULT || screen == CodesScreen.IMPORT -> screen = CodesScreen.LIST
        }
    }
    // After a save: the delete-the-picture reminder (M42) and the opt-in icon offer (M48), until OK.
    val afterSave by addVm.afterSave.collectAsStateWithLifecycle()
    afterSave?.let { a -> AfterSaveDialog(a) { download, setDomain -> addVm.afterSaveAnswered(download, setDomain) } }
    // The photo picker (§7.1, T31): a non-empty pick goes to receivePictures, whose changeAddScreen() clears the
    // screen it was opened from (import-confirmation T6); an empty one (cancelled) changes nothing.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICTURES)) { uris ->
        if (uris.isNotEmpty()) addVm.receivePictures(uris, TotpChannel.GALLERY)
    }
    val pickPicture: () -> Unit = {
        try {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Receive: no photo picker (${e.javaClass.simpleName})")
            showMessage(resources.getString(R.string.code_error_internal))
        }
    }
    // Each message once, on the screen it belongs to, or on the list when it ends the adding (§13). The
    // snackbar runs in the route's scope, so clearing the message does not cancel it.
    LaunchedEffect(addError) {
        val e = addError ?: return@LaunchedEffect
        if (e.toList && screen in ADD_SCREENS) screen = CodesScreen.LIST
        showMessage(resources.getString(e.text))
        addVm.errorShown()
    }
    val leaveAdd = { addVm.leave(); screen = CodesScreen.LIST }
    BackHandler(enabled = screen in ADD_SCREENS) { leaveAdd() }
    val checkPending = pending?.takeIf { screen == CodesScreen.CHECK }
    val checkState = check
    val importShown = importState?.takeIf { screen == CodesScreen.IMPORT }
    val resultShown = received?.takeIf { screen == CodesScreen.RESULT }
    // The condition of the branch below that composes CodeListScreen.
    val listShown = shown == null && screen != CodesScreen.TEXT && screen != CodesScreen.CAMERA &&
        !(checkPending != null && checkState != null) && importShown == null && resultShown == null

    // The jump check after a save (saved-code-in-view M3, T1–T3), read with the composed sections and screen.
    val composedSections by rememberUpdatedState(sections)
    val composedListShown by rememberUpdatedState(listShown)
    DisposableEffect(listState) {
        registerSavedRowJump { id -> jumpToSavedRow(id, composedListShown, composedSections, listState) }
        onDispose { registerSavedRowJump(null) }
    }

    // The countdown tones (strongbox-self-test §8.3): the open row's code and the grid on the list, the
    // shown code on the check screen; every other screen is silent.
    CountdownTones(
        on = tonesOn && (screen == CodesScreen.LIST || screen == CodesScreen.CHECK),
        code = when (screen) {
            CodesScreen.LIST -> (open as? OpenRow.Code)?.let { CodeTimer(it.expiresAt, it.periodMillis) }
            CodesScreen.CHECK -> check?.code?.let { CodeTimer(it.expiresAt, it.periodMillis) }
            else -> null
        },
        grid = screen == CodesScreen.LIST,
    )

    if (shown != null) {
        CodeDetailScreen(
            shown,
            showsStamp = shown.entity.id in stamps,
            now,
            onBack = { screen = CodesScreen.LIST; selectedId = null },
            onAction = { onAction(shown, it) },
            onRename = { onRename(shown.entity, it) },
            onSetDomain = { input, download -> onSetDomain(shown.entity, input, download) },
            refreshing = shown.entity.id in refreshing,
            onRefreshIcon = { confirmed -> onRefreshIcon(shown.entity, confirmed) },
            confirmIconTaps = confirmIconTaps,
            onSkipIconTapConfirmation = onSkipIconTapConfirmation,
        )
    } else if (screen == CodesScreen.TEXT) {
        TextScreen(
            secret = addVm.secretText,
            onSecretChange = { addVm.secretText = it },
            busy = addBusy,
            snackbarHostState = addSnackbarHostState,
            onBack = leaveAdd,
            onContinue = addVm::startTyped,
            onUseCamera = { addVm.changeAddScreen(); screen = useCameraTarget(checkCamera()) },
            onUsePicture = pickPicture,
        )
    } else if (screen == CodesScreen.CAMERA) {
        CameraScreen(
            cameraPermission,
            scan,
            snackbarHostState = addSnackbarHostState,
            onBack = leaveAdd,
            onRequesting = onCameraRequesting,
            onPermissionResult = { checkCamera() },
            onOpenSettings = onOpenCameraSettings,
            onUseText = {
                addVm.changeAddScreen()
                onTextScreen(true)
                switchToText()
            },
            onUsePicture = pickPicture,
            onText = addVm::onScanned,
            onScanAgain = addVm::scanAgain,
        )
    } else if (checkPending != null && checkState != null) {
        CheckScreen(
            checkPending,
            checkState,
            busy = addBusy,
            snackbarHostState = addSnackbarHostState,
            onBack = leaveAdd,
            onAutoPrompt = { addVm.autoPromptStarted(); onCheckPrompt(true) },
            onPrompt = { onCheckPrompt(false) },
            onCopy = onCopyCheck,
            onExpired = addVm::codeExpired,
            onConfirm = addVm::confirm,
            onCancel = addVm::cancel,
        )
    } else if (importShown != null) {
        ImportScreen(
            importShown,
            addBusy,
            addSnackbarHostState,
            onBack = leaveAdd,
            onImport = onImportPrompt,
            onCancel = leaveAdd,
            onDone = leaveAdd,
        )
    } else if (resultShown != null) {
        ResultScreen(
            resultShown,
            snackbarHostState = addSnackbarHostState,
            onBack = leaveAdd,
            onDone = leaveAdd,
            onScanNext = { addVm.changeAddScreen(); screen = useCameraTarget(checkCamera()) },
            onUsePicture = pickPicture,
        )
    } else {
        CodeListScreen(
            sorted,
            sections,
            stamps,
            query,
            onQueryChange = {
                onQueryChange(it)
                scope.launch { listState.scrollToItem(0) }
            },
            onSearchFocused = onCloseOpen,
            listState = listState,
            now = now,
            trashExpanded = trashSectionExpanded(trashExpanded, query),
            trashToggles = trashHeaderToggles(query),
            onToggleTrash = onToggleTrash,
            open = open,
            onTap = onTap,
            onCopy = onCopy,
            onManage = { selectedId = it.entity.id; screen = CodesScreen.DETAIL },
            onClaimTap = onClaimTap,
            onGestureEnded = onGestureEnded,
            onExpired = onExpired,
            onLeave = onLeave,
            onAction = onAction,
            awaitDeleteNowEnded = awaitDeleteNowEnded,
            onOpenInfo = onOpenInfo,
            onAdd = {
                val to = plusTarget(checkCamera())
                if (to == CodesScreen.TEXT) {
                    onTextScreen(true)
                    switchToText()
                } else {
                    screen = to
                }
            },
            snackbarHostState = snackbarHostState,
            offCard = offCard,
            navigationBar = navigationBar,
        )
    }
}

/**
 * The jump check (saved-code-in-view M3, T2, T3): called right after the frame that laid out the list with the
 * saved row of [id]. A fully visible row stays; otherwise [LazyListState.requestScrollToItem] hands the jump to
 * Compose, which lays it out in the next frame, without an animation and with the row at the top.
 */
private fun jumpToSavedRow(id: String, listShown: Boolean, sections: CodeSections, listState: LazyListState): SavedJump {
    if (!listShown) return SavedJump.NOT_SHOWN
    val index = savedRowIndex(sections, id) ?: return SavedJump.NOT_SHOWN
    val info = listState.layoutInfo
    val row = info.visibleItemsInfo.firstOrNull { it.key == id }
    if (row != null && fullyVisible(row.offset, row.size, info.viewportStartOffset, info.viewportEndOffset)) return SavedJump.IN_VIEW
    listState.requestScrollToItem(index)
    return SavedJump.JUMP_REQUESTED
}

private val ADD_SCREENS = setOf(CodesScreen.TEXT, CodesScreen.CAMERA, CodesScreen.CHECK, CodesScreen.RESULT, CodesScreen.IMPORT)

private const val TAG = "KeltKey"
