package app.keltkey

import app.keltkey.keystore.SecurityLevel
import app.keltkey.keystore.secureHardwareLevel
import java.util.UUID

/**
 * What this build accepts and claims (insecure-build M2, M3, M4; T1). Only the insecure build compiles this file,
 * from src/insecure/; the dev and release builds compile the hardware-only BuildSecurity from src/hardwareOnly/. It is
 * the build's only software-key path.
 */
object BuildSecurity {
    /** True: the TEE gate stays open and the insecure notice shows at every start (M3). */
    val INSECURE: Boolean = true

    /** The all-zero AAGUID, never KeltKey's (M4). */
    val AAGUID: UUID = UUID(0L, 0L)

    /** The level a new key is recorded with: secure hardware as Keystore reports it, anything else SOFTWARE (M3). */
    fun keyLevel(securityLevel: Int, authInSecureHardware: Boolean): SecurityLevel? =
        secureHardwareLevel(securityLevel, authInSecureHardware) ?: SecurityLevel.SOFTWARE
}
