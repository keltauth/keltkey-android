package net.keltsch.keltkey.authenticator

import net.keltsch.keltkey.data.AttestationTag
import net.keltsch.keltkey.data.CredentialEntity
import net.keltsch.keltkey.keystore.SecurityLevel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins which stored credential blocks a registration (passkey-trash M12): a ghost never does. */
class ExclusionTest {

    @Test
    fun anUnknownCredentialIsNotExcluded() {
        assertFalse(isExcluded(null, RP))
    }

    @Test
    fun aCredentialOfAnotherSiteIsNotExcluded() {
        assertFalse(isExcluded(row(rpId = "other.example"), RP))
    }

    @Test
    fun aWorkingCredentialOfTheSameSiteIsExcluded() {
        assertTrue(isExcluded(row(), RP))
    }

    @Test
    fun aGhostOfTheSameSiteIsNotExcluded() {
        assertFalse(isExcluded(row(deletedAt = 1L), RP))
    }

    @Test
    fun aBrokenCredentialOfTheSameSiteIsExcluded() {
        // Brokenness (the Keystore key is gone) is not a property of the row: the exclusion never
        // consults the Keystore, so a broken row looks exactly like a working one and still blocks.
        assertTrue(isExcluded(row(), RP))
    }

    private fun row(rpId: String = RP, deletedAt: Long? = null) = CredentialEntity(
        credentialId = "id",
        keystoreAlias = "alias-id",
        rpId = rpId,
        rpName = rpId,
        userHandle = byteArrayOf(1),
        userName = "alice",
        userDisplayName = "Alice",
        createdAt = 0L,
        lastUsedAt = null,
        signCount = 0L,
        securityLevel = SecurityLevel.STRONGBOX,
        aaguid = "00000000-0000-0000-0000-000000000000",
        attestation = AttestationTag.NONE,
        displayName = rpId,
        icon = null,
        deletedAt = deletedAt,
    )

    private companion object {
        const val RP = "example.com"
    }
}
