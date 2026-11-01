package net.keltsch.keltkey.ui.codes

import android.Manifest
import android.util.Log
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import net.keltsch.keltkey.R
import net.keltsch.keltkey.totp.QrAnalyzer
import java.util.concurrent.Executors

/**
 * The camera screen (totp-codes §6.5, §7.2, §7.3, M32, M35, T21, T22): the M25 message, then by the
 * permission state the preview and scanner, the request with *Allow camera*, or *Open camera
 * settings*, then *Use text instead* in every state. It is the only place that requests the camera
 * permission. One automatic request per visit, also while [permission] is
 * [CameraPermission.PERMANENTLY_DENIED] (the classification cannot tell a dismissed dialog from a
 * permanent denial); the visit flag is saveable, so a rotation does not request a second time while
 * Android's dialog is up, and this screen is composed only in `CodesRoute`'s camera branch, so leaving
 * it starts a new visit next time. A scan result ([scan]) replaces the preview until *Scan again*.
 */
@OptIn(ExperimentalMaterial3Api::class)                 // TopAppBar
@Composable
fun CameraScreen(
    permission: CameraPermission,
    scan: ScanState?,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    /** Just before each request: `MainActivity` records that KeltKey has asked (T21). */
    onRequesting: () -> Unit,
    /** The request's result arrived: `MainActivity` computes the permission state again. */
    onPermissionResult: () -> Unit,
    onOpenSettings: () -> Unit,
    onUseText: () -> Unit,
    onText: (String) -> Unit,
    onScanAgain: () -> Unit,
    onDone: () -> Unit,
) {
    var requestedThisVisit by rememberSaveable { mutableStateOf(false) }
    var deniedThisVisit by rememberSaveable { mutableStateOf(false) }
    var unavailable by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) deniedThisVisit = true
        onPermissionResult()
    }
    val request = {
        onRequesting()
        launcher.launch(Manifest.permission.CAMERA)
    }
    LaunchedEffect(Unit) {
        if (!requestedThisVisit) {
            requestedThisVisit = true
            if (launchOnEntry(permission)) request()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.camera_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.code_add_description), style = MaterialTheme.typography.bodyMedium)
            Card(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f).clipToBounds(), contentAlignment = Alignment.Center) {
                    when {
                        scan != null -> ScanResult(scan, onScanAgain, onDone)
                        permission == CameraPermission.GRANTED && unavailable -> Notice(stringResource(R.string.camera_unavailable))
                        permission == CameraPermission.GRANTED -> Scanner(onText, onUnavailable = { unavailable = true })
                        permission == CameraPermission.PERMANENTLY_DENIED -> Notice(stringResource(R.string.camera_permission_denied)) {
                            // Filled, as the Info page's *Open passkey settings* (M35).
                            Button(onClick = onOpenSettings) { Text(stringResource(R.string.open_camera_settings)) }
                        }
                        else -> Notice(stringResource(R.string.camera_permission_needed)) {
                            if (deniedThisVisit) Button(onClick = { request() }) { Text(stringResource(R.string.camera_allow)) }
                        }
                    }
                }
            }
            OutlinedButton(onClick = onUseText, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.use_text_instead))
            }
        }
    }
}

/** A text and, optionally, its button, centred in the camera area. */
@Composable
private fun Notice(text: String, button: @Composable () -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
        button()
    }
}

/** §7.3's results: a message with *Scan again*, an export's report, or the progress indicator. */
@Composable
private fun ScanResult(scan: ScanState, onScanAgain: () -> Unit, onDone: () -> Unit) {
    when (scan) {
        ScanState.Importing -> CircularProgressIndicator()
        is ScanState.Message -> Notice(stringResource(scan.text)) {
            Button(onClick = onScanAgain) { Text(stringResource(R.string.scan_again)) }
        }
        is ScanState.Duplicate -> Notice(
            stringResource(R.string.import_batch_duplicate) + "\n" +
                stringResource(R.string.import_batch_progress, scan.done, scan.size),
        ) {
            Button(onClick = onScanAgain) { Text(stringResource(R.string.scan_next)) }
        }
        is ScanState.Report -> {
            val lines = buildList {
                add(pluralStringResource(R.plurals.import_done, scan.saved, scan.saved))
                if (scan.hotp > 0) add(pluralStringResource(R.plurals.import_skipped_hotp, scan.hotp, scan.hotp))
                if (scan.invalid > 0) add(pluralStringResource(R.plurals.import_skipped_invalid, scan.invalid, scan.invalid))
                if (!scan.complete) add(stringResource(R.string.import_batch_progress, scan.done, scan.size))
            }
            Notice(lines.joinToString("\n")) {
                if (scan.complete) {
                    Button(onClick = onDone) { Text(stringResource(R.string.done)) }
                } else {
                    Button(onClick = onScanAgain) { Text(stringResource(R.string.scan_next)) }
                }
            }
        }
        is ScanState.TooMany -> Unit                            // received pictures only; the camera never produces it
    }
}

/**
 * The preview and the scanner (T22): `Preview` into [CameraXViewfinder] and `ImageAnalysis` with a fresh
 * [QrAnalyzer] on a single-thread executor, bound to the composition's lifecycle owner with the back
 * camera. Both are unbound when a text is delivered and when this leaves the composition; the executor
 * is shut down then. A binding failure or a camera in use elsewhere calls [onUnavailable].
 */
@Composable
private fun Scanner(onText: (String) -> Unit, onUnavailable: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val currentOnText by rememberUpdatedState(onText)
    val currentOnUnavailable by rememberUpdatedState(onUnavailable)
    var surfaceRequest by remember { mutableStateOf<SurfaceRequest?>(null) }
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val preview = remember { Preview.Builder().build() }
    val analysis = remember {
        ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                    )
                    .build(),
            )
            .build()
    }
    // A camera that another app holds, or that the system turned off, never delivers frames.
    val stateObserver = remember {
        Observer<CameraState> { state ->
            val error = state.error ?: return@Observer
            if (error.type == CameraState.ErrorType.CRITICAL ||
                error.code == CameraState.ERROR_CAMERA_IN_USE ||
                error.code == CameraState.ERROR_MAX_CAMERAS_IN_USE
            ) {
                Log.w(TAG, "Camera: unavailable (state error ${error.code})")
                currentOnUnavailable()
            }
        }
    }
    LaunchedEffect(Unit) {
        val p = try {
            ProcessCameraProvider.awaitInstance(context)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Camera: no camera provider (${e.javaClass.simpleName})")
            currentOnUnavailable()
            return@LaunchedEffect
        }
        preview.setSurfaceProvider { surfaceRequest = it }
        analysis.setAnalyzer(
            executor,
            QrAnalyzer { text ->
                p.unbind(preview, analysis)                     // stop the camera at the first decode (R3.9)
                currentOnText(text)
            },
        )
        try {
            camera = p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis).also {
                it.cameraInfo.cameraState.observe(owner, stateObserver)
            }
            provider = p
        } catch (e: Exception) {
            // No back camera (IllegalArgumentException) or a camera that cannot be configured.
            Log.w(TAG, "Camera: cannot bind (${e.javaClass.simpleName})")
            currentOnUnavailable()
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            camera?.cameraInfo?.cameraState?.removeObserver(stateObserver)
            provider?.unbind(preview, analysis)
            analysis.clearAnalyzer()
            executor.shutdown()
        }
    }
    surfaceRequest?.let { CameraXViewfinder(it, Modifier.fillMaxSize()) }
}

private const val TAG = "KeltKey"
