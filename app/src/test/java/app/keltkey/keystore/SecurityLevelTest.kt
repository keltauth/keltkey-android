package app.keltkey.keystore

import android.security.keystore.KeyProperties
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The secure-hardware rule shared by both BuildSecurity copies (insecure-build T2, §3.3): StrongBox, the TEE and
 * unknown-secure map to their level when user authentication is enforced by secure hardware; software, unknown and
 * every level without that enforcement map to null.
 */
class SecurityLevelTest {

    @Test
    fun secureHardwareLevelsMapWithAuthenticationInSecureHardware() {
        assertEquals(SecurityLevel.STRONGBOX, secureHardwareLevel(KeyProperties.SECURITY_LEVEL_STRONGBOX, true))
        assertEquals(
            SecurityLevel.TRUSTED_ENVIRONMENT,
            secureHardwareLevel(KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT, true),
        )
        assertEquals(SecurityLevel.UNKNOWN_SECURE, secureHardwareLevel(KeyProperties.SECURITY_LEVEL_UNKNOWN_SECURE, true))
    }

    @Test
    fun softwareAndUnknownAreNotSecureHardware() {
        assertEquals(0, KeyProperties.SECURITY_LEVEL_SOFTWARE)
        assertEquals(-2, KeyProperties.SECURITY_LEVEL_UNKNOWN)
        for (auth in listOf(false, true)) {
            assertNull(secureHardwareLevel(KeyProperties.SECURITY_LEVEL_SOFTWARE, auth))
            assertNull(secureHardwareLevel(KeyProperties.SECURITY_LEVEL_UNKNOWN, auth))
        }
    }

    @Test
    fun noLevelIsSecureHardwareWithoutAuthenticationInSecureHardware() {
        for (level in ALL_LEVELS) assertNull(level.toString(), secureHardwareLevel(level, false))
    }

    companion object {
        val ALL_LEVELS = listOf(
            KeyProperties.SECURITY_LEVEL_STRONGBOX,
            KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT,
            KeyProperties.SECURITY_LEVEL_UNKNOWN_SECURE,
            KeyProperties.SECURITY_LEVEL_SOFTWARE,
            KeyProperties.SECURITY_LEVEL_UNKNOWN,
        )
    }
}
