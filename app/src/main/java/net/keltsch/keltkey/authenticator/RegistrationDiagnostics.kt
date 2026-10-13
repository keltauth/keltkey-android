package net.keltsch.keltkey.authenticator

import net.keltsch.keltkey.webauthn.json.AttestationPresence
import net.keltsch.keltkey.webauthn.json.JsonInput

/** The result of the diagnostic origin probe. It is logged only and never decides anything. */
sealed interface OriginProbe {
    class Present(val origin: String) : OriginProbe
    object Absent : OriginProbe
    class Threw(val exceptionClass: String) : OriginProbe
}

/**
 * Builds the per-registration diagnostic line (design §7.1, §7.3). Pure and total: it settles the
 * unverified questions of design §5.3 from one logcat line per registration.
 */
object RegistrationDiagnostics {
    /**
     * Calls [getOrigin] for the log only. The broad `catch` is deliberate: the probe must never be
     * able to fail a registration (R1.7), and `getOrigin` may throw for a caller that is not
     * allowlisted. The exception message is not kept, only its class name.
     */
    fun probe(getOrigin: () -> String?): OriginProbe = try {
        getOrigin()?.let(OriginProbe::Present) ?: OriginProbe.Absent
    } catch (e: Exception) {
        OriginProbe.Threw(e.javaClass.simpleName)
    }

    /**
     * Cannot throw; its inputs are already validated ([rpId] by RpIdValidator, [literal] cleaned by
     * the parser). `absent` appears only when the member is missing, so `present("none")` and
     * `present(null)` stay distinguishable from it. The hash itself is never logged.
     */
    fun line(
        rpId: String?,
        packageName: String,
        origin: OriginProbe,
        clientDataHashSupplied: Boolean,
        presence: AttestationPresence,
        literal: String?,
    ): String {
        // clean() instead of JSONObject.quote(): Android's quote escapes "/", which would turn the
        // expected origin="https://webauthn.io" into "https:\/\/webauthn.io" (design §7.3).
        val originText = when (origin) {
            is OriginProbe.Present -> "\"" + JsonInput.clean(origin.origin) + "\""
            is OriginProbe.Absent -> "null"
            is OriginProbe.Threw -> "threw(${origin.exceptionClass})"
        }
        // PRESENT implies a non-null literal, so orEmpty() is unreachable; it only keeps this total.
        val attestationText = when (presence) {
            AttestationPresence.ABSENT -> "absent"
            AttestationPresence.PRESENT -> "present(${literal.orEmpty()})"
        }
        return "CreatePasskey: rpId=${rpId ?: "-"}, caller=$packageName, origin=$originText, " +
            "clientDataHash=${if (clientDataHashSupplied) "supplied" else "absent"}, " +
            "attestation=$attestationText"
    }
}
