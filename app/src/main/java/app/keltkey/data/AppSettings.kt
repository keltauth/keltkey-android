package app.keltkey.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.util.Log
import androidx.core.content.edit
import java.util.Locale
import app.keltkey.R

/** The view the main screen opens on after the gates (setup-settings-info-tabs M19). */
enum class StartView { PASSKEYS, CODES }

/**
 * User settings and state that the provider and the registration path read (design §9). Its own SharedPreferences file,
 * `app_settings`, because `Authenticator` reads it once per registration.
 *
 * Not backed up or transferred: `allowBackup="false"` plus the data-extraction rules exclude it,
 * so after a reinstall attestation is off again (network-on-request M11) and the welcome acceptance is reset.
 */
class AppSettings(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)

    /**
     * Whether a site that asks for attestation gets it. Default off (network-on-request M11): an absent
     * value counts as off, and so does a hand-edited file that holds a non-boolean.
     */
    var sendAttestation: Boolean
        get() = try {
            prefs.getBoolean(KEY_SEND_ATTESTATION, false)
        } catch (e: ClassCastException) {
            Log.w(TAG, "AppSettings: send_attestation unreadable; treating as off", e)
            false
        }
        // `commit()` directly: its result is logged (build-warnings M10).
        @SuppressLint("UseKtx") set(value) {
            if (!prefs.edit().putBoolean(KEY_SEND_ATTESTATION, value).commit()) {
                Log.w(TAG, "AppSettings: cannot save send_attestation")
            }
        }

    /** Set once KeltKey was seen turned on after acceptance (setup-settings-info-tabs T1); never cleared by the app. */
    var providerSetupDone: Boolean
        get() = try {
            prefs.getBoolean(KEY_PROVIDER_SETUP_DONE, false)
        } catch (e: ClassCastException) {
            Log.w(TAG, "AppSettings: provider_setup_done unreadable; treating as not done", e)
            false
        }
        set(value) { prefs.edit { putBoolean(KEY_PROVIDER_SETUP_DONE, value) } }

    /** Whether TOTP codes are turned on (setup-settings-info-tabs M17, T11). Default on; an unreadable value counts as on. */
    var totpEnabled: Boolean
        get() = try {
            prefs.getBoolean(KEY_TOTP_ENABLED, true)
        } catch (e: ClassCastException) {
            Log.w(TAG, "AppSettings: totp_enabled unreadable; treating as on", e)
            true
        }
        // `commit()` directly: its result is logged (build-warnings M10).
        @SuppressLint("UseKtx") set(value) {
            if (!prefs.edit().putBoolean(KEY_TOTP_ENABLED, value).commit()) Log.w(TAG, "AppSettings: cannot save totp_enabled")
        }

    /** Whether the notifications step was answered (app-check-on-use T11). Default false; unreadable counts as false. */
    var notificationsPrompted: Boolean
        get() = try {
            prefs.getBoolean(KEY_NOTIFICATIONS_PROMPTED, false)
        } catch (e: ClassCastException) {
            Log.w(TAG, "AppSettings: notifications_prompted unreadable; treating as not asked", e)
            false
        }
        // `commit()` directly: its result is logged (build-warnings M10).
        @SuppressLint("UseKtx") set(value) {
            if (!prefs.edit().putBoolean(KEY_NOTIFICATIONS_PROMPTED, value).commit()) {
                Log.w(TAG, "AppSettings: cannot save notifications_prompted")
            }
        }

    /**
     * Whether KeltKey has asked Android for `POST_NOTIFICATIONS` (app-check-on-use T11), so *Turn on notifications*
     * can tell a first request from a permission Android no longer asks for. Default false; unreadable counts as false.
     */
    var notificationsRequested: Boolean
        get() = try {
            prefs.getBoolean(KEY_NOTIFICATIONS_REQUESTED, false)
        } catch (e: ClassCastException) {
            Log.w(TAG, "AppSettings: notifications_requested unreadable; treating as not requested", e)
            false
        }
        // `commit()` directly: its result is logged (build-warnings M10).
        @SuppressLint("UseKtx") set(value) {
            if (!prefs.edit().putBoolean(KEY_NOTIFICATIONS_REQUESTED, value).commit()) {
                Log.w(TAG, "AppSettings: cannot save notifications_requested")
            }
        }

    /**
     * The chosen start view (setup-settings-info-tabs M19, T11). Default Passkeys; a missing, unknown or
     * unreadable value counts as Passkeys.
     */
    var startView: StartView
        get() {
            val raw = try {
                prefs.getString(KEY_START_VIEW, null)
            } catch (e: ClassCastException) {
                Log.w(TAG, "AppSettings: start_view unreadable; treating as PASSKEYS", e)
                null
            } ?: return StartView.PASSKEYS
            return StartView.entries.firstOrNull { it.name == raw }
                ?: StartView.PASSKEYS.also { Log.w(TAG, "AppSettings: start_view unknown; treating as PASSKEYS") }
        }
        // `commit()` directly: its result is logged (build-warnings M10).
        @SuppressLint("UseKtx") set(value) {
            if (!prefs.edit().putString(KEY_START_VIEW, value.name).commit()) Log.w(TAG, "AppSettings: cannot save start_view")
        }

    /**
     * Confirm before downloading a site icon (network-on-request M3). Default on; an unreadable value counts as on
     * (the side that asks). The key `icon_tap_downloads` of earlier builds is no longer read; nothing is migrated.
     */
    var confirmIconTapDownloads: Boolean
        get() = try {
            prefs.getBoolean(KEY_CONFIRM_ICON_TAP_DOWNLOADS, true)
        } catch (e: ClassCastException) {
            Log.w(TAG, "AppSettings: confirm_icon_tap_downloads unreadable; treating as on", e)
            true
        }
        // `commit()` directly: its result is logged (build-warnings M10).
        @SuppressLint("UseKtx") set(value) {
            if (!prefs.edit().putBoolean(KEY_CONFIRM_ICON_TAP_DOWNLOADS, value).commit()) {
                Log.w(TAG, "AppSettings: cannot save confirm_icon_tap_downloads")
            }
        }

    private val counterLock = Any()

    /** Every successful registration (network-on-request T1). Default 0; an unreadable value counts as 0. */
    val passkeysAdded: Long
        get() = readCounter(KEY_PASSKEYS_ADDED)

    /** The Snackbar marker (network-on-request T1): the [passkeysAdded] value of the last icon Snackbar that ended. Default 0; unreadable counts as 0. */
    var iconSnackbarShown: Long
        get() = readCounter(KEY_ICON_SNACKBAR_SHOWN)
        // `commit()` directly: its result is logged (build-warnings M10).
        @SuppressLint("UseKtx") set(value) {
            if (!prefs.edit().putLong(KEY_ICON_SNACKBAR_SHOWN, value).commit()) {
                Log.w(TAG, "AppSettings: cannot save icon_snackbar_shown")
            }
        }

    /** Increments [passkeysAdded] under a lock, written with apply() (network-on-request §3.1). Never throws. */
    fun notePasskeyAdded() {
        try {
            synchronized(counterLock) {
                prefs.edit { putLong(KEY_PASSKEYS_ADDED, readCounter(KEY_PASSKEYS_ADDED) + 1) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "AppSettings: cannot count the new passkey", e)
        }
    }

    private fun readCounter(key: String): Long = try {
        prefs.getLong(key, 0L)
    } catch (e: ClassCastException) {
        Log.w(TAG, "AppSettings: $key unreadable; treating as 0", e)
        0L
    }

    /** The reference hash of this build's en_US condition text (store-accepted-condition-text M3, T6); computed once. */
    private val referenceHash: String by lazy { conditionReferenceHash(referenceConditionText()) }

    private val acceptance = WelcomeAcceptance(
        object : AcceptanceStorage {
            override fun snapshot(): Map<String, *> = prefs.all

            // One edit and one commit, so the three values are written together or not at all (T2).
            // `commit()` directly: its result is returned (build-warnings M10).
            @SuppressLint("UseKtx")
            override fun write(acceptance: Acceptance): Boolean = prefs.edit()
                .putLong(KEY_ACCEPTED_AT, acceptance.acceptedAt)
                .putString(KEY_ACCEPTED_TEXT, acceptance.acceptedText)
                .putString(KEY_ACCEPTED_REFERENCE_HASH, acceptance.acceptedReferenceHash)
                .commit()
        },
        referenceHash = { referenceHash },
    )

    /**
     * The current acceptance, or null: the Welcome gate (store-accepted-condition-text M4). A record that
     * is incomplete or no longer matches the en_US condition text counts as null but stays stored (M6).
     * Read by MainActivity.
     */
    val welcomeAcceptance: Acceptance?
        get() = acceptance.current

    /**
     * Whether a current acceptance exists (store-accepted-condition-text M4, T4). Read by MainActivity,
     * the provider's create query and Authenticator.
     */
    val welcomeAccepted: Boolean
        get() = welcomeAcceptance != null

    /**
     * Stores the acceptance of [displayedText], the condition as shown on the Welcome page, and returns
     * the acceptance in effect (store-accepted-condition-text M1, M6). A current acceptance is kept;
     * otherwise the record is overwritten.
     */
    fun acceptWelcome(displayedText: String): Acceptance {
        val result = acceptance.accept(displayedText, System.currentTimeMillis())
        if (result.writeFailed) Log.w(TAG, "AppSettings: cannot save the welcome acceptance")
        return result.acceptance
    }

    /** The reference hash of this build, for the acceptance log line (store-accepted-condition-text T7). */
    val welcomeReferenceHash: String
        get() = referenceHash

    /** The en_US condition text, independent of the app's and the system's locale (store-accepted-condition-text M3). */
    private fun referenceConditionText(): String {
        val config = Configuration(appContext.resources.configuration).apply { setLocale(Locale.US) }
        val us = appContext.createConfigurationContext(config)
        return us.getString(R.string.welcome_confirm, us.getString(R.string.product_name))
    }

    private companion object {
        const val TAG = "KeltKey"
        const val KEY_SEND_ATTESTATION = "send_attestation"
        const val KEY_PROVIDER_SETUP_DONE = "provider_setup_done"
        const val KEY_TOTP_ENABLED = "totp_enabled"
        const val KEY_START_VIEW = "start_view"
        const val KEY_CONFIRM_ICON_TAP_DOWNLOADS = "confirm_icon_tap_downloads"
        const val KEY_PASSKEYS_ADDED = "passkeys_added"
        const val KEY_ICON_SNACKBAR_SHOWN = "icon_snackbar_shown"
        const val KEY_NOTIFICATIONS_PROMPTED = "notifications_prompted"
        const val KEY_NOTIFICATIONS_REQUESTED = "notifications_requested"
    }
}
