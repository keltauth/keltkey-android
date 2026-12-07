package app.keltkey.keystore

import android.security.keystore.KeyProperties
import androidx.annotation.StringRes
import app.keltkey.R

/** Security level of a key (insecure-build T2). Only the insecure build records SOFTWARE (BuildSecurity.keyLevel). */
enum class SecurityLevel(@param:StringRes val label: Int) {
    STRONGBOX(R.string.security_level_strongbox),
    TRUSTED_ENVIRONMENT(R.string.security_level_tee),
    UNKNOWN_SECURE(R.string.security_level_unknown_secure),
    SOFTWARE(R.string.security_level_software),
}

/** The secure-hardware level of a Keystore [securityLevel] (KeyProperties.SECURITY_LEVEL_*), or null for any other
 *  level or when user authentication is not enforced by secure hardware. Pure. */
fun secureHardwareLevel(securityLevel: Int, authInSecureHardware: Boolean): SecurityLevel? = when {
    !authInSecureHardware -> null
    securityLevel == KeyProperties.SECURITY_LEVEL_STRONGBOX -> SecurityLevel.STRONGBOX
    securityLevel == KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> SecurityLevel.TRUSTED_ENVIRONMENT
    securityLevel == KeyProperties.SECURITY_LEVEL_UNKNOWN_SECURE -> SecurityLevel.UNKNOWN_SECURE
    else -> null
}
