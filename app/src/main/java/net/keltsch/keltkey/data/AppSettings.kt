package net.keltsch.keltkey.data

import android.content.Context
import android.util.Log

/**
 * User settings and state that the provider and the registration path read (design §9). Its own SharedPreferences file,
 * `app_settings`, because `Authenticator` reads it once per registration.
 *
 * Not backed up or transferred: `allowBackup="false"` plus the data-extraction rules exclude it,
 * so after a reinstall the setting is on again (R3.5) and the welcome acceptance is reset.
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

    /**
     * When the user accepted the Welcome page, in epoch milliseconds, or null if not accepted
     * (welcome-gate-info-page M4, T1). Only a stored Long greater than 0 counts; a missing key,
     * a hand-edited non-Long and 0 or less count as not accepted, the safe side.
     */
    val welcomeAcceptedAt: Long?
        get() = try {
            prefs.getLong(KEY_WELCOME_ACCEPTED_AT, 0L).takeIf { it > 0L }
        } catch (e: ClassCastException) {
            Log.w(TAG, "AppSettings: welcome_accepted_at unreadable; treating as not accepted", e)
            null
        }

    /**
     * Whether the Welcome page was accepted: exactly when its moment is stored (M4). Read by
     * MainActivity, the provider's create query and Authenticator. There is no way to revoke it.
     */
    val welcomeAccepted: Boolean
        get() = welcomeAcceptedAt != null

    /**
     * Stores the acceptance for good (until Clear storage or reinstall) and returns its moment. An
     * already stored moment is kept, so the date never changes.
     */
    fun acceptWelcome(): Long {
        welcomeAcceptedAt?.let { return it }
        val now = System.currentTimeMillis()
        if (!prefs.edit().putLong(KEY_WELCOME_ACCEPTED_AT, now).commit()) {
            Log.w(TAG, "AppSettings: cannot save welcome_accepted_at")
        }
        return now
    }

    private companion object {
        const val TAG = "KeltKey"
        const val KEY_SEND_ATTESTATION = "send_attestation"
        const val KEY_WELCOME_ACCEPTED_AT = "welcome_accepted_at"
    }
}
