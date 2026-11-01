package net.keltsch.keltkey.ui.codes

import android.content.ActivityNotFoundException
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import net.keltsch.keltkey.R
import net.keltsch.keltkey.data.TotpChannel
import net.keltsch.keltkey.data.TotpEntity
import net.keltsch.keltkey.totp.TotpAlgorithm
import net.keltsch.keltkey.ui.credentials.PasskeyAction
import net.keltsch.keltkey.ui.credentials.listCollator
import net.keltsch.keltkey.ui.credentials.trashHeaderToggles
import net.keltsch.keltkey.ui.credentials.trashSectionExpanded

/**
 * The Codes area (totp-codes §7.1, §8, §10.3): the Codes list, the management screen of the selected
 * code, the camera, text, check and result screens. No navigation library, as `CredentialsRoute`: the
 * state-driven composition shows one [CodesScreen] at a time; the selected id is kept here (G1). The
 * search text and the trash expansion come from `MainActivity` (M13, T13), the open row from
 * `CodesViewModel` (§8.2), the pending entry, the check state and the received result from [addVm] (§7).
 * [CodesScreen.CHECK] shows only while [AddCodeViewModel.pending] is set and [CodesScreen.RESULT] only
 * while [AddCodeViewModel.received] is set, so after a save, a discard or a process restore they fall
 * back to the list. The photo picker is registered here (T31). "+" goes by [plusTarget], *Use camera instead* by [useCameraTarget], with the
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
    /** The open row's copy control (§9). */
    onCopy: (OpenRow.Code) -> Unit,
    onClaimTap: () -> Unit,
    onGestureEnded: (tap: Boolean) -> Unit,
    onExpired: (OpenRow) -> Unit,
    /** Closes the open row: focusing the search field (§8.2). */
    onCloseOpen: () -> Unit,
    /** The Codes list leaves the composition (§8.2); `MainActivity` ignores a configuration change. */
    onLeave: () -> Unit,
    /** Returns once the entry's *Delete now* is no longer in progress (G1f-M28). */
    awaitDeleteNowEnded: suspend (String) -> Unit,
    onRename: (TotpEntity, String) -> Unit,
    onSetDomain: (TotpEntity, String) -> Unit,
    onRefreshIcon: (TotpEntity) -> Unit,
    refreshing: Set<String>,
    onOpenInfo: () -> Unit,
    stoppedAlgorithms: List<TotpAlgorithm>,
    onTryStrongBox: (TotpAlgorithm) -> Unit,
    addVm: AddCodeViewModel,
    /** The check screen's prompt for the current key (§7.6); `MainActivity` runs it under its one-prompt guard. */
    onCheckPrompt: () -> Unit,
    /** The check screen's copy control (§9). */
    onCopyCheck: (ShownCode) -> Unit,
    /** The camera permission state, as last computed by `MainActivity` (T21). */
    cameraPermission: CameraPermission,
    /** Computes the camera permission state now, and returns it (at each "+" and *Use camera instead*). */
    checkCamera: () -> CameraPermission,
    /** Just before each permission request (T21). */
    onCameraRequesting: () -> Unit,
    onOpenCameraSettings: () -> Unit,
    navigationBar: @Composable () -> Unit,
) {
    val listState = rememberLazyListState()
    val unnamed = stringResource(R.string.code_unnamed)
    val locale = LocalConfiguration.current.locales[0]
    val collator = remember(locale) { listCollator(locale) }
    val sorted = remember(items, unnamed, collator) { items?.let { sortCodes(it, unnamed, collator) } }
    val dates = remember(sorted, unnamed, collator) { sameNameDates(sorted.orEmpty(), unnamed, collator) }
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
    BackHandler(enabled = shown != null) { screen = CodesScreen.LIST; selectedId = null }

    val pending by addVm.pending.collectAsStateWithLifecycle()
    val check by addVm.check.collectAsStateWithLifecycle()
    val scan by addVm.scan.collectAsStateWithLifecycle()
    val received by addVm.received.collectAsStateWithLifecycle()
    val addBusy by addVm.busy.collectAsStateWithLifecycle()
    val addError by addVm.error.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current
    // One effect derives the add screen from both states, whatever the order in which they arrive: a
    // pending entry opens the check screen, a received result the result screen; without them, both
    // fall back to the list (§7.1).
    LaunchedEffect(screen, pending, received) {
        when {
            pending != null -> if (screen != CodesScreen.CHECK) { screen = CodesScreen.CHECK; selectedId = null }
            received != null -> if (screen != CodesScreen.RESULT) { screen = CodesScreen.RESULT; selectedId = null }
            screen == CodesScreen.CHECK || screen == CodesScreen.RESULT -> screen = CodesScreen.LIST
        }
    }
    // A code saved straight from a link (M45): its management screen opens once the list holds it.
    val openAfterSave by addVm.openAfterSave.collectAsStateWithLifecycle()
    LaunchedEffect(openAfterSave, items) {
        val id = openAfterSave ?: return@LaunchedEffect
        if (items?.any { it.entity.id == id } == true) {
            selectedId = id
            screen = CodesScreen.DETAIL
            addVm.openedAfterSave()
        }
    }
    // The delete-the-picture reminder after a code from a picture was saved (M42), until acknowledged.
    val savedReminder by addVm.savedReminder.collectAsStateWithLifecycle()
    if (savedReminder != Reminder.NONE) {
        AlertDialog(
            onDismissRequest = {},
            text = { Text(stringResource(R.string.picture_delete_code)) },
            confirmButton = {
                TextButton(onClick = addVm::reminderAcknowledged) { Text(stringResource(R.string.picture_reminder_ok)) }
            },
        )
    }
    // The photo picker (§7.1, T31): a non-empty pick goes to receivePictures, whose leave() clears the
    // screen it was opened from; an empty one (cancelled) changes nothing.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICTURES)) { uris ->
        if (uris.isNotEmpty()) addVm.receivePictures(uris, TotpChannel.GALLERY)
    }
    val pickPicture: () -> Unit = {
        try {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Receive: no photo picker (${e.javaClass.simpleName})")
            val text = resources.getString(R.string.code_error_internal)
            scope.launch { snackbarHostState.showSnackbar(text, duration = SnackbarDuration.Long) }
        }
    }
    // Each message once, on the screen it belongs to, or on the list when it ends the adding (§13). The
    // snackbar runs in the route's scope, so clearing the message does not cancel it.
    LaunchedEffect(addError) {
        val e = addError ?: return@LaunchedEffect
        if (e.toList && screen in ADD_SCREENS) screen = CodesScreen.LIST
        val text = resources.getString(e.text)
        scope.launch { snackbarHostState.showSnackbar(text, duration = SnackbarDuration.Long) }
        addVm.errorShown()
    }
    val leaveAdd = { addVm.leave(); screen = CodesScreen.LIST }
    BackHandler(enabled = screen in ADD_SCREENS) { leaveAdd() }
    val checkPending = pending?.takeIf { screen == CodesScreen.CHECK }
    val checkState = check
    val resultShown = received?.takeIf { screen == CodesScreen.RESULT }

    if (shown != null) {
        CodeDetailScreen(
            shown,
            now,
            onBack = { screen = CodesScreen.LIST; selectedId = null },
            onAction = { onAction(shown, it) },
            onRename = { onRename(shown.entity, it) },
            onSetDomain = { onSetDomain(shown.entity, it) },
            refreshing = shown.entity.id in refreshing,
            onRefreshIcon = { onRefreshIcon(shown.entity) },
        )
    } else if (screen == CodesScreen.TEXT) {
        TextScreen(
            secret = addVm.secretText,
            onSecretChange = { addVm.secretText = it },
            busy = addBusy,
            snackbarHostState = snackbarHostState,
            onBack = leaveAdd,
            onContinue = addVm::startTyped,
            onUseCamera = { addVm.leave(); screen = useCameraTarget(checkCamera()) },
            onUsePicture = pickPicture,
        )
    } else if (screen == CodesScreen.CAMERA) {
        CameraScreen(
            cameraPermission,
            scan,
            snackbarHostState = snackbarHostState,
            onBack = leaveAdd,
            onRequesting = onCameraRequesting,
            onPermissionResult = { checkCamera() },
            onOpenSettings = onOpenCameraSettings,
            onUseText = { addVm.leave(); screen = CodesScreen.TEXT },
            onUsePicture = pickPicture,
            onText = addVm::onScanned,
            onScanAgain = addVm::scanAgain,
            onDone = { addVm.batchDone(); screen = CodesScreen.LIST },
        )
    } else if (checkPending != null && checkState != null) {
        CheckScreen(
            checkPending,
            checkState,
            busy = addBusy,
            snackbarHostState = snackbarHostState,
            onBack = leaveAdd,
            onAutoPrompt = { addVm.autoPromptStarted(); onCheckPrompt() },
            onPrompt = onCheckPrompt,
            onCopy = onCopyCheck,
            onExpired = addVm::codeExpired,
            onAccept = addVm::accept,
            onRetry = addVm::rejectRetry,
            onCancel = addVm::rejectCancel,
            onStopAnswered = addVm::stopOfferAnswered,
        )
    } else if (resultShown != null) {
        ResultScreen(
            resultShown,
            snackbarHostState = snackbarHostState,
            onBack = leaveAdd,
            onDone = leaveAdd,
            onBatchDone = { addVm.batchDone(); screen = CodesScreen.LIST },
            onScanNext = { addVm.leave(); screen = useCameraTarget(checkCamera()) },
            onUsePicture = pickPicture,
        )
    } else {
        CodeListScreen(
            sorted,
            sections,
            dates,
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
            stoppedAlgorithms = stoppedAlgorithms,
            onTryStrongBox = onTryStrongBox,
            onAdd = { screen = plusTarget(checkCamera()) },
            snackbarHostState = snackbarHostState,
            navigationBar = navigationBar,
        )
    }
}

private val ADD_SCREENS = setOf(CodesScreen.TEXT, CodesScreen.CAMERA, CodesScreen.CHECK, CodesScreen.RESULT)

private const val TAG = "KeltKey"
