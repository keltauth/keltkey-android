package net.keltsch.keltkey.data

import net.keltsch.keltkey.keystore.SecurityLevel
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * One assertion per row of design §6.4. The derivation is pure, so every case is a JVM test
 * (R7.1): no Context, no network, no Compose runtime.
 */
class NormalizedNameTest {

    // --- Rule 2: derived from the rpId, because the stored name equals it (Authenticator's
    // `rpName = options.rpName ?: client.rpId` default makes "no name sent" look like this).

    @Test
    fun subdomainsAreDroppedToTheRegistrableDomain() {
        assertEquals("example.com", normalizedName("login.account.example.com", "login.account.example.com"))
    }

    @Test
    fun anAlreadyRegistrableDomainIsKeptAsIs() {
        assertEquals("webauthn.io", normalizedName("webauthn.io", "webauthn.io"))
    }

    @Test
    fun aKnownSecondLevelUnderATwoLetterCcTldKeepsThreeLabels() {
        assertEquals("acme.co.uk", normalizedName("login.acme.co.uk", "login.acme.co.uk"))
        assertEquals("acme.com.au", normalizedName("shop.acme.com.au", "shop.acme.com.au"))
        assertEquals("example.co.jp", normalizedName("a.b.c.example.co.jp", "a.b.c.example.co.jp"))
    }

    @Test
    fun twoLabelsAreKeptUnderACcTldWithoutASecondLevel() {
        assertEquals("example.ac", normalizedName("example.ac", "example.ac"))
    }

    @Test
    fun aMultiLabelSuffixOutsideThePatternResolvesToTheSuffix() {
        // Documented limitation: github.io is a public suffix the nine-label heuristic cannot know.
        // Shortening is never wrong about *which* site, only less specific; the URL: row is authoritative.
        assertEquals("github.io", normalizedName("user.github.io", "user.github.io"))
    }

    @Test
    fun oneLabelTooManyIsKeptWhereACcTldHasNoSecondLevelRegistry() {
        // Documented limitation: ac.de is not a public suffix, so the heuristic keeps three labels.
        assertEquals("shop.ac.de", normalizedName("shop.ac.de", "shop.ac.de"))
    }

    @Test
    fun aSingleLabelHostIsReturnedAsIs() {
        // Unreachable through RpIdValidator (it demands two labels); pins the function's totality (R3.5).
        assertEquals("localhost", normalizedName("localhost", "localhost"))
    }

    @Test
    fun punycodeIsKeptVerbatim() {
        // No IDN decoding (D4): decoding would import homograph ambiguity into a security label.
        assertEquals(
            "xn--bcher-kva.example",
            normalizedName("xn--bcher-kva.example", "xn--bcher-kva.example"),
        )
    }

    // --- Rule 1: a usable stored rp_name wins, and the unusable cases that fall back.

    @Test
    fun aUsableStoredNameWinsOverTheDerivation() {
        // The multi-tenant case of R3.2: the tenant sits left of the host, so the RP's own name is better.
        assertEquals("Acme Corp (EU)", normalizedName("tenant.acme.com", "Acme Corp (EU)"))
    }

    @Test
    fun aBlankNameFallsBackToTheDerivation() {
        assertEquals("example.com", normalizedName("example.com", "   "))
    }

    @Test
    fun aNameEqualToTheRpIdIgnoringCaseFallsBackToTheDerivation() {
        assertEquals("example.com", normalizedName("example.com", "EXAMPLE.COM"))
    }

    @Test
    fun anOverlongNameFallsBackToTheDerivation() {
        assertEquals("example.com", normalizedName("example.com", "x".repeat(65)))
    }

    @Test
    fun aNameWithALineBreakFallsBackToTheDerivation() {
        assertEquals("example.com", normalizedName("example.com", "Acme\nCorp"))
    }

    @Test
    fun aNameDifferingOnlyInCaseAndTrailingDotFallsBackToTheDerivation() {
        // Both sides are canonicalised, so the "name equals rpId" rule cannot be defeated by a
        // trailing dot or a case variation. RpIdValidator lower-cases the rpId and rejects a
        // trailing dot, so such a variation can only ever arrive on the name side.
        assertEquals("example.com", normalizedName("login.example.com", "Login.Example.COM."))
    }

    @Test
    fun aCaseAndDotVariationOnTheRpIdSideIsCanonicalisedToo() {
        // Function-level only — unreachable through the validator. Pins the totality of
        // canonicalHost(rpId): the display path never rejects a row, whatever shape the string has.
        assertEquals("example.com", normalizedName("Login.Example.COM.", "Login.Example.COM."))
    }

    // --- Security: a crafted rp_name must never reach the header (design §6.2, §6.3).

    @Test
    fun securityABidiOverrideInTheNameNeverReachesTheHeader() {
        // "\u202Emoc.elpmaxe" is a right-to-left override in front of a reversed host: it would
        // render as a convincing "example.com". JsonInput.clean strips \p{Cc} only, so the
        // display path must reject \p{Cf} as well — the spoof falls back to the rpId derivation.
        assertEquals("example.com", normalizedName("example.com", "\u202Emoc.elpmaxe"))
    }

    @Test
    fun securityAZeroWidthSpaceInTheNameNeverReachesTheHeader() {
        // A zero-width space splits a label invisibly, so the visible characters are not the
        // string's boundaries. Also \p{Cf}, also rejected.
        assertEquals("example.com", normalizedName("example.com", "Acme\u200BCorp"))
    }

    // --- Degenerate input.

    @Test
    fun anEmptyRpIdAndNameYieldAnEmptyString() {
        // Cannot occur (rp_id is NOT NULL and validated); documented so the function stays total
        // and invents no placeholder string, which would need R and break purity.
        assertEquals("", normalizedName("", ""))
    }

    // --- The entity extension both screens call.

    @Test
    fun theEntityExtensionDerivesFromTheStoredColumns() {
        assertEquals("example.com", entity(rpId = "login.example.com", rpName = "login.example.com").normalizedName())
        assertEquals("Acme Corp (EU)", entity(rpId = "tenant.acme.com", rpName = "Acme Corp (EU)").normalizedName())
    }

    private fun entity(rpId: String, rpName: String) = CredentialEntity(
        credentialId = "cred",
        keystoreAlias = "alias",
        rpId = rpId,
        rpName = rpName,
        userHandle = byteArrayOf(1),
        userName = "user@example.com",
        userDisplayName = "User",
        createdAt = 0L,
        lastUsedAt = null,
        signCount = 0L,
        securityLevel = SecurityLevel.STRONGBOX,
        aaguid = "00000000-0000-0000-0000-000000000000",
        attestation = AttestationTag.NONE,
        displayName = normalizedName(rpId, rpName),
        icon = null,
    )
}
