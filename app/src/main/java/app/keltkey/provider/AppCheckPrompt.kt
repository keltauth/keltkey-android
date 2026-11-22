package app.keltkey.provider

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import kotlinx.coroutines.CompletableDeferred

/**
 * Shows the app-check question through [show] and waits for the answer (network-on-request M4, T9).
 * Runs on the main thread; afterwards the activity shows its progress indicator again.
 */
suspend fun askAppCheck(activity: Activity, rpId: String, packageName: String, show: (ProviderStatus) -> Unit): Boolean {
    val answer = CompletableDeferred<Boolean>()
    show(ProviderStatus.AskAppCheck(appLabel(activity, packageName), rpId) { answer.complete(it) })
    return try {
        answer.await()
    } finally {
        show(ProviderStatus.Working)
    }
}

/**
 * The calling app's sanitized label, else its package name (network-on-request T8, M14). The manifest's
 * only `<queries>` entry, the launcher intent, makes apps with a launcher activity visible; no
 * `QUERY_ALL_PACKAGES`. An app Android still hides (one without a launcher activity) is shown by its
 * package name. The label is chosen by the caller, so it is shown only, never stored or logged.
 */
fun appLabel(context: Context, packageName: String): String {
    val pm = context.packageManager
    val label = try {
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0))
    } catch (e: PackageManager.NameNotFoundException) {
        Log.d(TAG, "AppCheckPrompt: $packageName not visible; showing the package name")
        null
    }
    return sanitizeAppLabel(label, packageName)
}

private const val TAG = "KeltKey"
