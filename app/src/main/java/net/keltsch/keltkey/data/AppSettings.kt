package net.keltsch.keltkey.data

import android.content.Context
import android.content.res.Configuration
import android.util.Log
import java.util.Locale
import net.keltsch.keltkey.R

/** The view the main screen opens on after the gates (setup-settings-info-tabs M19). */
enum class StartView { PASSKEYS, CODES }

/**
 * User settings and state that the provider and the registration path read (design §9). Its own SharedPreferences file,
 * `app_settings`, because `Authenticator` reads it once per registration.
 *
 * Not backed up or transferred: `allowBackup="false"` plus the data-extraction rules exclude it,
 * so after a reinstall the setting is on again (R3.5) and the welcome acceptance is reset.
 */
class AppSettings(context: Context) {
    private val appContext = context.applicationContext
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

    /** Set once KeltKey was seen turned on after acceptance (setup-settings-info-tabs T1); never cleared by the app. */
    var providerSetupDone: Boolean
        get() = try {
            prefs.getBoolean(KEY_PROVIDER_SETUP_DONE, false)
        } catch (e: ClassCastException) {
            Log.w(TAG, "AppSettings: provider_setup_done unreadable; treating as not done", e)
            false
        }
        set(value) { prefs.edit().putBoolean(KEY_PROVIDER_SETUP_DONE, value).apply() }

    /** Whether TOTP codes are turned on (setup-settings-info-tabs M17, T11). Default on; an unreadable value counts as on. */
    var totpEnabled: Boolean
        get() = try {
            prefs.getBoolean(KEY_TOTP_ENABLED, true)
        } catch (e: ClassCastException) {
            Log.w(TAG, "AppSettings: totp_enabled unreadable; treating as on", e)
            true
        }
        set(value) {
            if (!prefs.edit().putBoolean(KEY_TOTP_ENABLED, value).commit()) Log.w(TAG, "AppSettings: cannot save totp_enabled")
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
        set(value) {
            if (!prefs.edit().putString(KEY_START_VIEW, value.name).commit()) Log.w(TAG, "AppSettings: cannot save start_view")
        }

    /** The reference hash of this build's en_US condition text (store-accepted-condition-text M3, T6); computed once. */
    private val referenceHash: String by lazy { conditionReferenceHash(referenceConditionText()) }

    private val acceptance = WelcomeAcceptance(
        object : AcceptanceStorage {
            override fun snapshot(): Map<String, *> = prefs.all

            // One edit and one commit, so the three values are written together or not at all (T2).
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
    }
}
