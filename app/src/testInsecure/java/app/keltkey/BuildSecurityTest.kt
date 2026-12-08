package app.keltkey

import android.security.keystore.KeyProperties
import app.keltkey.keystore.SecurityLevel
import app.keltkey.keystore.secureHardwareLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The insecure build's BuildSecurity (insecure-build M2, M3, M4; T1, T17): insecure, the all-zero AAGUID, and every
 * key that secureHardwareLevel does not map to secure hardware recorded as SOFTWARE.
 */
class BuildSecurityTest {

    private val levels = listOf(
        KeyProperties.SECURITY_LEVEL_STRONGBOX,
        KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT,
        KeyProperties.SECURITY_LEVEL_UNKNOWN_SECURE,
        KeyProperties.SECURITY_LEVEL_SOFTWARE,
        KeyProperties.SECURITY_LEVEL_UNKNOWN,
    )

    @Test
    fun theInsecureBuildIsInsecure() {
        assertTrue(BuildSecurity.INSECURE)
    }

    @Test
    fun theInsecureBuildUsesTheAllZeroAaguid() {
        assertEquals("00000000-0000-0000-0000-000000000000", BuildSecurity.AAGUID.toString())
    }

    @Test
    fun keysOutsideSecureHardwareAreSoftwareAndTheOthersKeepTheirLevel() {
        for (level in levels) for (auth in listOf(false, true)) {
            val expected = secureHardwareLevel(level, auth) ?: SecurityLevel.SOFTWARE
            assertEquals("($level, $auth)", expected, BuildSecurity.keyLevel(level, auth))
        }
        assertEquals(SecurityLevel.SOFTWARE, BuildSecurity.keyLevel(KeyProperties.SECURITY_LEVEL_SOFTWARE, true))
        assertEquals(SecurityLevel.TRUSTED_ENVIRONMENT, BuildSecurity.keyLevel(KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT, true))
    }
}
