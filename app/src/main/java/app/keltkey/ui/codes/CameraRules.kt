package app.keltkey.ui.codes

/**
 * The screens of the Codes view (totp-codes §7.1, G1; [IMPORT]: import-confirmation T1). `CodesRoute` keeps the id
 * for [DETAIL] itself.
 */
enum class CodesScreen { LIST, DETAIL, CAMERA, TEXT, CHECK, RESULT, IMPORT }

/**
 * Camera permission as KeltKey sees it (totp-codes M35, T21, R2.8). Android does not tell "never
 * asked" from "permanently denied", so whether KeltKey has asked is tracked by the app.
 */
enum class CameraPermission { NOT_GRANTED, GRANTED, PERMANENTLY_DENIED }

fun cameraPermission(granted: Boolean, asked: Boolean, showRationale: Boolean) = when {
    granted -> CameraPermission.GRANTED
    asked && !showRationale -> CameraPermission.PERMANENTLY_DENIED
    else -> CameraPermission.NOT_GRANTED
}

/** Where "+" goes: the camera screen, or the text screen while the permission is permanently denied. */
fun plusTarget(p: CameraPermission) = if (p == CameraPermission.PERMANENTLY_DENIED) CodesScreen.TEXT else CodesScreen.CAMERA

/** *Use camera instead* always opens the camera screen, which is the authority on the permission (T21). */
@Suppress("UNUSED_PARAMETER")
fun useCameraTarget(p: CameraPermission) = CodesScreen.CAMERA

/** Whether the camera screen requests the permission when a visit starts: once per visit, also when PERMANENTLY_DENIED. */
fun launchOnEntry(p: CameraPermission) = p != CameraPermission.GRANTED
