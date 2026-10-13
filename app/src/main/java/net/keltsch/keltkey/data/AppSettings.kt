package net.keltsch.keltkey.data

import android.content.Context
import android.util.Log

/**
 * User settings that the registration path reads (design §9). Its own SharedPreferences file,
 * separate from `ui_prefs`, because `Authenticator` reads it once per registration.
 *
 * Not backed up or transferred: `allowBackup="false"` plus the data-extraction rules exclude it,
 * so after a reinstall the setting is on again (R3.5).
 */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)

    /**
     * Whether a site that asks for attestation gets it. Default on. A hand-edited file that holds a
     * non-boolean counts as off, which is the privacy-safe side.
     */
    var sendAttestation: Boolean
        get() = try {
            prefs.getBoolean(KEY_SEND_ATTESTATION, true)
        } catch (e: ClassCastException) {
            Log.w(TAG, "AppSettings: send_attestation unreadable; treating as off", e)
            false
        }
        set(value) {
            // Explicit edit() rather than the KTX helper: commit() returns whether it was written.
            if (!prefs.edit().putBoolean(KEY_SEND_ATTESTATION, value).commit()) {
                Log.w(TAG, "AppSettings: cannot save send_attestation")
            }
        }

    private companion object {
        const val TAG = "KeltKey"
        const val KEY_SEND_ATTESTATION = "send_attestation"
    }
}
