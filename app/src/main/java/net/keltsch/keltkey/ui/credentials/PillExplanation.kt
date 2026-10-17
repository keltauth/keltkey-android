package net.keltsch.keltkey.ui.credentials

import androidx.annotation.StringRes
import net.keltsch.keltkey.R
import net.keltsch.keltkey.data.AttestationTag
import net.keltsch.keltkey.keystore.SecurityLevel

/**
 * The eight pill states and their short explanations (design §12.1). Each explanation
 * describes only the state its pill shows, never the other possible states (R5.2).
 *
 * In the UI package because `keystore/SecurityLevel.kt` does not change (AC22). The title is the
 * pill's own label resource, reused, so a renamed pill cannot disagree with its explanation title.
 */
enum class PillExplanation(
    @param:StringRes val title: Int,
    @param:StringRes val body: Int,
    /** The body takes the countdown text (e.g. "in 29 days") as %1$s. */
    val takesCountdown: Boolean = false,
    /** The body takes the app name as %1$s. */
    val takesAppName: Boolean = false,
) {
    STRONGBOX(R.string.security_level_strongbox, R.string.explain_strongbox),
    TEE(R.string.security_level_tee, R.string.explain_tee),
    SECURE_HARDWARE(R.string.security_level_unknown_secure, R.string.explain_unknown_secure),
    ATTESTED(R.string.attestation_pill, R.string.explain_attested, takesAppName = true),
    ATTESTED_VIA_CLIENT(R.string.attestation_pill, R.string.explain_attested_via_client, takesAppName = true),
    BROKEN(R.string.broken_pill, R.string.explain_broken),
    DELETED(R.string.deleted_pill, R.string.explain_deleted, takesCountdown = true),
    DELETED_BROKEN(R.string.deleted_pill, R.string.explain_deleted_broken, takesCountdown = true),
    ;

    companion object {
        /**
         * Total over the three security levels. Deliberately not extended to brokenness: [BROKEN]
         * is selected by the `!hasKey` branch in `Pills`, which keeps a stored column and a
         * computed Keystore fact apart.
         */
        fun of(level: SecurityLevel): PillExplanation = when (level) {
            SecurityLevel.STRONGBOX -> STRONGBOX
            SecurityLevel.TRUSTED_ENVIRONMENT -> TEE
            SecurityLevel.UNKNOWN_SECURE -> SECURE_HARDWARE
        }

        /**
         * The attested pill's explanation for a stored tag, or `null` iff `!tag.isAttested` — so
         * this one lookup decides both *whether* the pill appears and *which* sentence it opens.
         *
         * [ATTESTED] and [ATTESTED_VIA_CLIENT] deliberately share `title`
         * (`R.string.attestation_pill`): the label stays a single "Attested" for both variants and
         * only the explanation differs (M16). `isAttested` is unchanged and still covers both, so
         * the `🪪` row marker (R2.3) and the `🪪 ` tag prefix (R4.2) are untouched.
         */
        fun ofAttested(tag: AttestationTag): PillExplanation? = when (tag) {
            AttestationTag.ANDROID_KEY -> ATTESTED
            AttestationTag.ANDROID_KEY_VIA_CLIENT -> ATTESTED_VIA_CLIENT
            AttestationTag.NONE -> null
        }

        /** The Deleted pill's sentence: a broken ghost cannot be restored (M9). */
        fun ofTrash(hasKey: Boolean): PillExplanation = if (hasKey) DELETED else DELETED_BROKEN
    }
}
