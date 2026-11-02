package net.keltsch.keltkey.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The marker rule behind the `verified` icon after the name and the "Attested" pill (design §7,
 * totp-codes M43) — one predicate read by both, so they cannot drift. The `Attestation tag:` value
 * is the plain tag.
 */
class AttestationTagTest {

    @Test
    fun bothAndroidKeyVariantsAreAttestedAndNoneIsNot() {
        assertTrue(AttestationTag.ANDROID_KEY.isAttested)
        assertTrue(AttestationTag.ANDROID_KEY_VIA_CLIENT.isAttested)
        assertFalse(AttestationTag.NONE.isAttested)
    }

    @Test
    fun allSixTagTimesHasKeyCombinationsProduceTheDocumentedCues() {
        // The two header cues are independent: `attested` comes from the stored tag, `broken` from
        // the computed Keystore fact, and brokenness is a text style rather than a marker (R7.1,
        // design §8.5). This is the boolean pair the shared header consumes.
        val expected = mapOf(
            (AttestationTag.ANDROID_KEY to true) to (true to false),
            (AttestationTag.ANDROID_KEY to false) to (true to true),
            (AttestationTag.ANDROID_KEY_VIA_CLIENT to true) to (true to false),
            (AttestationTag.ANDROID_KEY_VIA_CLIENT to false) to (true to true),
            (AttestationTag.NONE to true) to (false to false),
            (AttestationTag.NONE to false) to (false to true),
        )
        var combinations = 0
        for (tag in AttestationTag.entries) {
            for (hasKey in listOf(true, false)) {
                combinations++
                val where = "$tag/hasKey=$hasKey"
                assertEquals(where, expected.getValue(tag to hasKey), tag.isAttested to !hasKey)
            }
        }
        assertEquals(6, combinations)
    }
}
