package app.keltkey

import android.security.keystore.KeyProperties
import app.keltkey.keystore.SecurityLevel
import app.keltkey.webauthn.WebAuthn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The hardware-only BuildSecurity of the dev and release builds (insecure-build M1, M4, M11; T1, T17): not insecure,
 * KeltKey's AAGUID, and every key outside secure hardware refused.
 */
class BuildSecurityTest {

    @Test
    fun theDevBuildIsNotInsecure() {
        assertFalse(BuildSecurity.INSECURE)
    }

    @Test
    fun theDevBuildUsesKeltKeysAaguid() {
        assertEquals(WebAuthn.AAGUID, BuildSecurity.AAGUID)
        assertEquals("a3b129e7-c506-4636-93af-f263c305f1dd", BuildSecurity.AAGUID.toString())
    }

    @Test
    fun keysOutsideSecureHardwareAreRefused() {
        for (auth in listOf(false, true)) {
            assertNull(BuildSecurity.keyLevel(KeyProperties.SECURITY_LEVEL_SOFTWARE, auth))
            assertNull(BuildSecurity.keyLevel(KeyProperties.SECURITY_LEVEL_UNKNOWN, auth))
        }
        for (level in listOf(
            KeyProperties.SECURITY_LEVEL_STRONGBOX,
            KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT,
            KeyProperties.SECURITY_LEVEL_UNKNOWN_SECURE,
        )) {
            assertNull(level.toString(), BuildSecurity.keyLevel(level, false))
        }
    }

    @Test
    fun keysInSecureHardwareKeepTheirLevel() {
        assertEquals(SecurityLevel.STRONGBOX, BuildSecurity.keyLevel(KeyProperties.SECURITY_LEVEL_STRONGBOX, true))
        assertEquals(
            SecurityLevel.TRUSTED_ENVIRONMENT,
            BuildSecurity.keyLevel(KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT, true),
        )
        assertEquals(SecurityLevel.UNKNOWN_SECURE, BuildSecurity.keyLevel(KeyProperties.SECURITY_LEVEL_UNKNOWN_SECURE, true))
    }
}
