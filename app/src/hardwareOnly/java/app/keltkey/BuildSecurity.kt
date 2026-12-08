package app.keltkey

import app.keltkey.keystore.SecurityLevel
import app.keltkey.keystore.secureHardwareLevel
import app.keltkey.webauthn.WebAuthn
import java.util.UUID

/**
 * What this build accepts and claims (insecure-build M1, M4, M11; T1). The dev and release builds compile this file
 * from src/hardwareOnly/; the insecure build compiles its own BuildSecurity from src/insecure/ instead.
 */
object BuildSecurity {
    /** False: the TEE gate applies and the insecure notice never shows. */
    val INSECURE: Boolean = false

    /** KeltKey's AAGUID, the one in FIDO MDS. */
    val AAGUID: UUID = WebAuthn.AAGUID

    /** The level a new key is recorded with, or null: every key outside secure hardware is refused. */
    fun keyLevel(securityLevel: Int, authInSecureHardware: Boolean): SecurityLevel? =
        secureHardwareLevel(securityLevel, authInSecureHardware)
}
