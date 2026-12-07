package app.keltkey.ui.credentials

import app.keltkey.R
import app.keltkey.data.AttestationTag
import app.keltkey.data.isAttested
import app.keltkey.keystore.SecurityLevel
import app.keltkey.totp.TotpAlgorithm
import app.keltkey.ui.codes.ShownOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The tag → explanation mapping behind the Attested pill (design §12.1). A plain JVM test: the
 * enum is ordinary Kotlin holding `@StringRes` ints, so no Android or Compose runtime is involved.
 *
 * What this pins is M16: the two attested variants share one pill *label* and differ only in their
 * explanation *text*. Resource ints are compared with `assertTrue(a != b)` rather than
 * `assertNotEquals`, which would bind to the `(long, long)` overload.
 */
class PillExplanationTest {

    @Test
    fun ofAttestedMapsEachTagToItsOwnExplanation() {
        assertEquals(PillExplanation.ATTESTED, PillExplanation.ofAttested(AttestationTag.ANDROID_KEY))
        assertEquals(
            PillExplanation.ATTESTED_VIA_CLIENT,
            PillExplanation.ofAttested(AttestationTag.ANDROID_KEY_VIA_CLIENT),
        )
        assertNull(PillExplanation.ofAttested(AttestationTag.NONE))
    }

    @Test
    fun theTwoAttestedVariantsShareTheirLabelButNotTheirText() {
        val direct = PillExplanation.ATTESTED
        val viaClient = PillExplanation.ATTESTED_VIA_CLIENT
        // One "Attested" pill: the label resource is literally the same one (M16).
        assertEquals(direct.title, viaClient.title)
        assertTrue("the attested variants must not share one explanation", direct.body != viaClient.body)
    }

    @Test
    fun theAttestedPillAppearsExactlyWhereIsAttestedSaysSo() {
        // The presence rule stays tied to the shared predicate that also drives the `verified` icon
        // after the name (R2.3, totp-codes M43), so the pill cannot drift away from the icon; the
        // *Attestation tag:* row shows the plain tag value.
        for (tag in AttestationTag.entries) {
            assertEquals(tag.toString(), tag.isAttested, PillExplanation.ofAttested(tag) != null)
        }
    }

    @Test
    fun thereAreTwentyFourStatesWithTwentyFourDistinctTexts() {
        assertEquals(24, PillExplanation.entries.size)
        val bodies = PillExplanation.entries.map { it.body }
        assertEquals("every pill state needs its own text", bodies.size, bodies.distinct().size)
    }

    @Test
    fun ofMapsEachLevelToItsPasskeyState() {
        assertEquals(PillExplanation.STRONGBOX, PillExplanation.of(SecurityLevel.STRONGBOX))
        assertEquals(PillExplanation.TEE, PillExplanation.of(SecurityLevel.TRUSTED_ENVIRONMENT))
        assertEquals(PillExplanation.SECURE_HARDWARE, PillExplanation.of(SecurityLevel.UNKNOWN_SECURE))
        assertEquals(PillExplanation.SOFTWARE, PillExplanation.of(SecurityLevel.SOFTWARE))
    }

    /** insecure-build T10: both "Software" pills are titled with the level's label and have their own body. */
    @Test
    fun theSoftwarePillsTakeTheSoftwareLabelAndTheirOwnBodies() {
        assertEquals(R.string.security_level_software, SecurityLevel.SOFTWARE.label)
        assertEquals(R.string.security_level_software, PillExplanation.SOFTWARE.title)
        assertEquals(R.string.explain_software, PillExplanation.SOFTWARE.body)
        assertEquals(R.string.security_level_software, PillExplanation.CODE_SOFTWARE.title)
        assertEquals(R.string.explain_code_software, PillExplanation.CODE_SOFTWARE.body)
    }

    @Test
    fun ofTrashPicksTheGhostOrTheBrokenGhostSentence() {
        assertEquals(PillExplanation.DELETED, PillExplanation.ofTrash(hasKey = true))
        assertEquals(PillExplanation.DELETED_BROKEN, PillExplanation.ofTrash(hasKey = false))
    }

    @Test
    fun onlyTheDeletedSentencesTakeTheCountdown() {
        assertEquals(
            setOf(
                PillExplanation.DELETED,
                PillExplanation.DELETED_BROKEN,
                PillExplanation.CODE_DELETED,
                PillExplanation.CODE_DELETED_BROKEN,
            ),
            PillExplanation.entries.filter { it.takesCountdown }.toSet(),
        )
    }

    @Test
    fun onlyTheAttestedSentencesTakeTheAppName() {
        assertEquals(
            setOf(PillExplanation.ATTESTED, PillExplanation.ATTESTED_VIA_CLIENT),
            PillExplanation.entries.filter { it.takesProductName }.toSet(),
        )
    }

    @Test
    fun noSentenceTakesBothTheAppNameAndTheCountdown() {
        // The detail screen formats a body with one argument; two would leave a raw %1$s or a wrong one.
        assertTrue(PillExplanation.entries.none { it.takesProductName && it.takesCountdown })
    }

    @Test
    fun theTwoDeletedVariantsShareTheirLabel() {
        assertEquals(PillExplanation.DELETED.title, PillExplanation.DELETED_BROKEN.title)
    }

    @Test
    fun ofCodeMapsEachLevelToItsCodeState() {
        assertEquals(PillExplanation.CODE_STRONGBOX, PillExplanation.ofCode(SecurityLevel.STRONGBOX))
        assertEquals(PillExplanation.CODE_TEE, PillExplanation.ofCode(SecurityLevel.TRUSTED_ENVIRONMENT))
        assertEquals(PillExplanation.CODE_SECURE_HARDWARE, PillExplanation.ofCode(SecurityLevel.UNKNOWN_SECURE))
        assertEquals(PillExplanation.CODE_SOFTWARE, PillExplanation.ofCode(SecurityLevel.SOFTWARE))
    }

    @Test
    fun ofCodeTrashPicksTheCodeGhostOrTheBrokenCodeGhostSentence() {
        assertEquals(PillExplanation.CODE_DELETED, PillExplanation.ofCodeTrash(hasKey = true))
        assertEquals(PillExplanation.CODE_DELETED_BROKEN, PillExplanation.ofCodeTrash(hasKey = false))
    }

    @Test
    fun theCodeStrongBoxAndTeePillsTakeTheNonTranslatableLevelNames() {
        assertEquals(R.string.security_level_strongbox, PillExplanation.CODE_STRONGBOX.title)
        assertEquals(R.string.security_level_tee, PillExplanation.CODE_TEE.title)
    }

    @Test
    fun theCodeEntriesUseTheCodeTwinsNeverThePasskeyKeys() {
        assertEquals(R.string.code_deleted_pill, PillExplanation.CODE_DELETED.title)
        assertEquals(R.string.explain_code_deleted, PillExplanation.CODE_DELETED.body)
        assertEquals(R.string.code_deleted_pill, PillExplanation.CODE_DELETED_BROKEN.title)
        assertEquals(R.string.explain_code_deleted_broken, PillExplanation.CODE_DELETED_BROKEN.body)
        assertEquals(R.string.code_broken_pill, PillExplanation.CODE_BROKEN.title)
        assertEquals(R.string.explain_code_broken, PillExplanation.CODE_BROKEN.body)
        assertEquals(R.string.code_security_level_unknown_secure, PillExplanation.CODE_SECURE_HARDWARE.title)
        assertEquals(R.string.explain_code_unknown_secure, PillExplanation.CODE_SECURE_HARDWARE.body)
        assertEquals(R.string.explain_code_strongbox, PillExplanation.CODE_STRONGBOX.body)
        assertEquals(R.string.explain_code_tee, PillExplanation.CODE_TEE.body)
    }

    @Test
    fun noCodeEntryUsesAPasskeyText() {
        val passkeyKeys = setOf(
            R.string.deleted_pill,
            R.string.explain_deleted,
            R.string.explain_deleted_broken,
            R.string.broken_pill,
            R.string.explain_broken,
            R.string.security_level_unknown_secure,
            R.string.explain_strongbox,
            R.string.explain_tee,
            R.string.explain_unknown_secure,
            R.string.explain_software,
        )
        val codeEntries = PillExplanation.entries.filter { it.name.startsWith("CODE_") }
        assertEquals(15, codeEntries.size)
        for (e in codeEntries) {
            assertTrue("${e.name} uses a passkey title", e.title !in passkeyKeys)
            assertTrue("${e.name} uses a passkey body", e.body !in passkeyKeys)
        }
    }

    @Test
    fun ofAlgorithmMapsEachAlgorithmToItsPillTitledWithItsLabel() {
        for (a in TotpAlgorithm.entries) {
            val pill = PillExplanation.ofAlgorithm(a)
            assertEquals(a.labelRes, pill.title)
        }
        assertEquals(R.string.explain_code_sha1, PillExplanation.CODE_SHA1.body)
        assertEquals(R.string.explain_code_sha256, PillExplanation.CODE_SHA256.body)
        assertEquals(R.string.explain_code_sha512, PillExplanation.CODE_SHA512.body)
    }

    @Test
    fun ofOriginMapsEachShownOriginToItsPillTitledWithItsLabel() {
        val bodies = mapOf(
            ShownOrigin.CAMERA to R.string.explain_origin_camera,
            ShownOrigin.GALLERY to R.string.explain_origin_gallery,
            ShownOrigin.SHARED to R.string.explain_origin_shared,
            ShownOrigin.TYPED to R.string.explain_origin_typed,
            ShownOrigin.IMPORTED to R.string.explain_origin_imported,
        )
        for (o in ShownOrigin.entries) {
            val pill = PillExplanation.ofOrigin(o)
            assertTrue("${pill.name} is not an origin state", pill.name.startsWith("CODE_ORIGIN_"))
            assertEquals(o.label, pill.title)
            assertEquals(bodies.getValue(o), pill.body)
        }
        assertEquals(5, ShownOrigin.entries.map { PillExplanation.ofOrigin(it) }.distinct().size)
    }

    @Test
    fun theTwoCodeDeletedVariantsShareTheirLabel() {
        assertEquals(PillExplanation.CODE_DELETED.title, PillExplanation.CODE_DELETED_BROKEN.title)
    }
}
