package app.keltkey.keystore

import androidx.annotation.StringRes
import app.keltkey.R

/** Hardware security level of a credential key. SOFTWARE keys are never created. */
enum class SecurityLevel(@param:StringRes val label: Int) {
    STRONGBOX(R.string.security_level_strongbox),
    TRUSTED_ENVIRONMENT(R.string.security_level_tee),
    UNKNOWN_SECURE(R.string.security_level_unknown_secure),
}
