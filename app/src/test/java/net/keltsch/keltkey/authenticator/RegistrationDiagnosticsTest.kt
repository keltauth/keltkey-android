package net.keltsch.keltkey.authenticator

import net.keltsch.keltkey.webauthn.json.AttestationPresence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RegistrationDiagnosticsTest {

    private fun line(
        rpId: String? = "webauthn.io",
        packageName: String = "com.example.relay",
        origin: OriginProbe = OriginProbe.Present("https://webauthn.io"),
        clientDataHashSupplied: Boolean = true,
        presence: AttestationPresence = AttestationPresence.ABSENT,
        literal: String? = null,
    ) = RegistrationDiagnostics.line(rpId, packageName, origin, clientDataHashSupplied, presence, literal)

    @Test
    fun theDecisiveHybridObservationHasTheExpectedShape() {
        assertEquals(
            "CreatePasskey: rpId=webauthn.io, caller=com.example.relay, origin=\"https://webauthn.io\", " +
                "clientDataHash=supplied, attestation=absent",
            line(),
        )
    }

    @Test
    fun absentAndPresentNoneAndPresentNullAllDiffer() {
        val absent = line(presence = AttestationPresence.ABSENT, literal = null)
        val presentNone = line(presence = AttestationPresence.PRESENT, literal = "\"none\"")
        val presentNull = line(presence = AttestationPresence.PRESENT, literal = "null")
        assertTrue(absent.endsWith("attestation=absent"))
        assertTrue(presentNone.endsWith("attestation=present(\"none\")"))
        assertTrue(presentNull.endsWith("attestation=present(null)"))
        assertNotEquals(absent, presentNone)
        assertNotEquals(absent, presentNull)
        assertNotEquals(presentNone, presentNull)
    }

    @Test
    fun theStringFortyTwoDiffersFromTheNumber() {
        val number = line(presence = AttestationPresence.PRESENT, literal = "42")
        val string = line(presence = AttestationPresence.PRESENT, literal = "\"42\"")
        assertTrue(number.endsWith("attestation=present(42)"))
        assertTrue(string.endsWith("attestation=present(\"42\")"))
        assertNotEquals(number, string)
    }

    @Test
    fun anAbsentRpIdIsRenderedAsADash() {
        assertTrue(line(rpId = null).startsWith("CreatePasskey: rpId=-, caller=com.example.relay,"))
    }

    @Test
    fun originVariantsAreDistinguishable() {
        assertTrue(line(origin = OriginProbe.Absent).contains(", origin=null, "))
        assertTrue(
            line(origin = OriginProbe.Threw("IllegalStateException"))
                .contains(", origin=threw(IllegalStateException), "),
        )
    }

    @Test
    fun anAbsentHashIsRenderedAsAbsent() {
        assertTrue(line(clientDataHashSupplied = false).contains(", clientDataHash=absent, "))
    }

    @Test
    fun probeReportsAValueOrItsAbsence() {
        val present = RegistrationDiagnostics.probe { "https://webauthn.io" }
        assertTrue(present is OriginProbe.Present)
        assertEquals("https://webauthn.io", (present as OriginProbe.Present).origin)
        assertTrue(RegistrationDiagnostics.probe { null } is OriginProbe.Absent)
    }

    @Test
    fun probeNeverThrows() {
        for (e in listOf(IllegalArgumentException("boom"), IllegalStateException("boom"))) {
            val result = RegistrationDiagnostics.probe { throw e }
            assertTrue(result is OriginProbe.Threw)
            assertEquals(e.javaClass.simpleName, (result as OriginProbe.Threw).exceptionClass)
        }
    }

    @Test
    fun probeDoesNotLeakTheExceptionMessage() {
        val result = RegistrationDiagnostics.probe { throw IllegalStateException("secret-origin-detail") }
        assertTrue(line(origin = result).contains("origin=threw(IllegalStateException)"))
        assertTrue(!line(origin = result).contains("secret-origin-detail"))
    }
}
