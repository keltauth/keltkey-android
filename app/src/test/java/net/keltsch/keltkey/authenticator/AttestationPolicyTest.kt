package net.keltsch.keltkey.authenticator

import net.keltsch.keltkey.data.AttestationTag
import net.keltsch.keltkey.webauthn.json.AttestationPreference
import net.keltsch.keltkey.webauthn.json.AttestationPresence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttestationPolicyTest {

    /** The design §5.2 table, restated row by row: setting, then a readable preference, then absent+client. */
    private fun fromTable(
        preference: AttestationPreference,
        presence: AttestationPresence,
        caller: CallerRole,
        setting: Boolean,
    ): AttestationDecision = when {
        // Row 1: the setting is off for any caller and any member.
        !setting -> AttestationDecision.SETTING_OFF
        // Rows 4 and 5: indirect / direct / enterprise, for both caller roles.
        preference != AttestationPreference.NONE -> AttestationDecision.RP_REQUESTED
        // Row 6: the member is absent and the caller filters the response itself.
        caller == CallerRole.WEBAUTHN_CLIENT && presence == AttestationPresence.ABSENT ->
            AttestationDecision.UNREADABLE_PREFERENCE
        // Rows 2 and 3: an app caller with no member, and any readable "none".
        else -> AttestationDecision.NONE_REQUESTED
    }

    @Test
    fun decideCoversAllThirtyTwoCombinations() {
        var combinations = 0
        for (preference in AttestationPreference.entries) {
            for (presence in AttestationPresence.entries) {
                for (caller in CallerRole.entries) {
                    for (setting in listOf(true, false)) {
                        combinations++
                        val where = "$preference/$presence/$caller/sendAttestation=$setting"
                        assertEquals(
                            where,
                            fromTable(preference, presence, caller, setting),
                            AttestationPolicy.decide(preference, presence, caller, setting),
                        )
                    }
                }
            }
        }
        assertEquals(32, combinations)
    }

    @Test
    fun clientWithAbsentMemberAttestsAsUnreadablePreference() {
        val decision = AttestationPolicy.decide(
            AttestationPreference.NONE, AttestationPresence.ABSENT, CallerRole.WEBAUTHN_CLIENT, true,
        )
        assertEquals(AttestationDecision.UNREADABLE_PREFERENCE, decision)
        assertTrue(decision.attempts)
    }

    @Test
    fun clientWithReadablePreferenceFollowsTheRp() {
        // A present "none", an unknown value and an explicit JSON null all parse to NONE, so they
        // are readable and must not attest, even though the caller is the WebAuthn client.
        val none = AttestationPolicy.decide(
            AttestationPreference.NONE, AttestationPresence.PRESENT, CallerRole.WEBAUTHN_CLIENT, true,
        )
        assertEquals(AttestationDecision.NONE_REQUESTED, none)
        assertFalse(none.attempts)
        for (preference in listOf(
            AttestationPreference.INDIRECT, AttestationPreference.DIRECT, AttestationPreference.ENTERPRISE,
        )) {
            val decision = AttestationPolicy.decide(
                preference, AttestationPresence.PRESENT, CallerRole.WEBAUTHN_CLIENT, true,
            )
            assertEquals(preference.name, AttestationDecision.RP_REQUESTED, decision)
            assertTrue(preference.name, decision.attempts)
        }
    }

    @Test
    fun appCallerKeepsTheEarlierBehaviour() {
        val absent = AttestationPolicy.decide(
            AttestationPreference.NONE, AttestationPresence.ABSENT, CallerRole.APP, true,
        )
        assertEquals(AttestationDecision.NONE_REQUESTED, absent)
        assertFalse(absent.attempts)
        for (preference in listOf(
            AttestationPreference.INDIRECT, AttestationPreference.DIRECT, AttestationPreference.ENTERPRISE,
        )) {
            assertEquals(
                preference.name,
                AttestationDecision.RP_REQUESTED,
                AttestationPolicy.decide(preference, AttestationPresence.PRESENT, CallerRole.APP, true),
            )
        }
    }

    @Test
    fun settingOffNeverAttests() {
        for (preference in AttestationPreference.entries) {
            for (presence in AttestationPresence.entries) {
                for (caller in CallerRole.entries) {
                    val decision = AttestationPolicy.decide(preference, presence, caller, false)
                    val where = "$preference/$presence/$caller"
                    assertEquals(where, AttestationDecision.SETTING_OFF, decision)
                    assertFalse(where, decision.attempts)
                }
            }
        }
    }

    @Test
    fun absentMemberWithADirectPreferenceStillCountsAsRequested() {
        // The parser guarantees PRESENT for direct, so this combination cannot occur in practice.
        // decide must not depend on that invariant: it checks the preference first.
        for (caller in CallerRole.entries) {
            assertEquals(
                caller.name,
                AttestationDecision.RP_REQUESTED,
                AttestationPolicy.decide(
                    AttestationPreference.DIRECT, AttestationPresence.ABSENT, caller, true,
                ),
            )
        }
    }

    @Test
    fun callerRoleFollowsTheClientFlag() {
        assertEquals(CallerRole.WEBAUTHN_CLIENT, CallerRole.of(true))
        assertEquals(CallerRole.APP, CallerRole.of(false))
    }

    @Test
    fun tagFollowsTheRoleAndTheReturnedStatement() {
        assertEquals(AttestationTag.ANDROID_KEY_VIA_CLIENT, AttestationPolicy.tag(CallerRole.WEBAUTHN_CLIENT, true))
        assertEquals(AttestationTag.ANDROID_KEY, AttestationPolicy.tag(CallerRole.APP, true))
        // A fallback to none is tagged NONE whoever the caller was.
        for (caller in CallerRole.entries) {
            assertEquals(caller.name, AttestationTag.NONE, AttestationPolicy.tag(caller, false))
        }
    }

    @Test
    fun storedTagNamesAreStable() {
        assertEquals(
            listOf("ANDROID_KEY", "NONE", "ANDROID_KEY_VIA_CLIENT"),
            AttestationTag.entries.map { it.name },
        )
        for (tag in AttestationTag.entries) {
            assertTrue(tag.name, tag.name.matches(Regex("[A-Z_]+")))
        }
    }
}
