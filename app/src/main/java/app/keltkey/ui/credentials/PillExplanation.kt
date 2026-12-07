package app.keltkey.ui.credentials

import androidx.annotation.StringRes
import app.keltkey.R
import app.keltkey.data.AttestationTag
import app.keltkey.keystore.SecurityLevel
import app.keltkey.totp.TotpAlgorithm
import app.keltkey.ui.codes.ShownOrigin

/**
 * The twenty-four pill states and their short explanations (design §12.1; the fifteen `CODE_*` states,
 * totp-codes §10.3; `SOFTWARE` and `CODE_SOFTWARE`, insecure-build T10). Each explanation describes
 * only the state its pill shows, never the other possible states (R5.2). The code states use the
 * code twins, never the passkey keys (T29).
 *
 * The title is the pill's own label resource, reused, so a renamed pill cannot disagree with its
 * explanation title.
 */
enum class PillExplanation(
    @param:StringRes val title: Int,
    @param:StringRes val body: Int,
    /** The body takes the countdown text (e.g. "in 29 days") as %1$s. */
    val takesCountdown: Boolean = false,
    /** The body takes the product name (`product_name`) as %1$s (setup-settings-info-tabs M20). */
    val takesProductName: Boolean = false,
) {
    STRONGBOX(R.string.security_level_strongbox, R.string.explain_strongbox),
    TEE(R.string.security_level_tee, R.string.explain_tee),
    SECURE_HARDWARE(R.string.security_level_unknown_secure, R.string.explain_unknown_secure),
    SOFTWARE(R.string.security_level_software, R.string.explain_software),
    ATTESTED(R.string.attestation_pill, R.string.explain_attested, takesProductName = true),
    ATTESTED_VIA_CLIENT(R.string.attestation_pill, R.string.explain_attested_via_client, takesProductName = true),
    BROKEN(R.string.broken_pill, R.string.explain_broken),
    DELETED(R.string.deleted_pill, R.string.explain_deleted, takesCountdown = true),
    DELETED_BROKEN(R.string.deleted_pill, R.string.explain_deleted_broken, takesCountdown = true),
    CODE_STRONGBOX(R.string.security_level_strongbox, R.string.explain_code_strongbox),
    CODE_TEE(R.string.security_level_tee, R.string.explain_code_tee),
    CODE_SECURE_HARDWARE(R.string.code_security_level_unknown_secure, R.string.explain_code_unknown_secure),
    CODE_SOFTWARE(R.string.security_level_software, R.string.explain_code_software),
    CODE_BROKEN(R.string.code_broken_pill, R.string.explain_code_broken),
    CODE_DELETED(R.string.code_deleted_pill, R.string.explain_code_deleted, takesCountdown = true),
    CODE_DELETED_BROKEN(R.string.code_deleted_pill, R.string.explain_code_deleted_broken, takesCountdown = true),
    CODE_SHA1(R.string.algorithm_sha1, R.string.explain_code_sha1),
    CODE_SHA256(R.string.algorithm_sha256, R.string.explain_code_sha256),
    CODE_SHA512(R.string.algorithm_sha512, R.string.explain_code_sha512),
    CODE_ORIGIN_CAMERA(R.string.origin_camera, R.string.explain_origin_camera),
    CODE_ORIGIN_GALLERY(R.string.origin_gallery, R.string.explain_origin_gallery),
    CODE_ORIGIN_SHARED(R.string.origin_shared, R.string.explain_origin_shared),
    CODE_ORIGIN_TYPED(R.string.origin_typed, R.string.explain_origin_typed),
    CODE_ORIGIN_IMPORTED(R.string.origin_imported, R.string.explain_origin_imported),
    ;

    companion object {
        /**
         * Total over the four security levels. Deliberately not extended to brokenness: [BROKEN]
         * is selected by the `!hasKey` branch in `Pills`, which keeps a stored column and a
         * computed Keystore fact apart.
         */
        fun of(level: SecurityLevel): PillExplanation = when (level) {
            SecurityLevel.STRONGBOX -> STRONGBOX
            SecurityLevel.TRUSTED_ENVIRONMENT -> TEE
            SecurityLevel.UNKNOWN_SECURE -> SECURE_HARDWARE
            SecurityLevel.SOFTWARE -> SOFTWARE
        }

        /**
         * The attested pill's explanation for a stored tag, or `null` iff `!tag.isAttested` — so
         * this one lookup decides both *whether* the pill appears and *which* sentence it opens.
         *
         * [ATTESTED] and [ATTESTED_VIA_CLIENT] deliberately share `title`
         * (`R.string.attestation_pill`): the label stays a single "Attested" for both variants and
         * only the explanation differs (M16). `isAttested` is unchanged and still covers both, so
         * it also decides the `verified` icon after the name (totp-codes M43); the *Attestation tag:*
         * row shows the plain tag value.
         */
        fun ofAttested(tag: AttestationTag): PillExplanation? = when (tag) {
            AttestationTag.ANDROID_KEY -> ATTESTED
            AttestationTag.ANDROID_KEY_VIA_CLIENT -> ATTESTED_VIA_CLIENT
            AttestationTag.NONE -> null
        }

        /** The Deleted pill's sentence: a broken ghost cannot be restored (M9). */
        fun ofTrash(hasKey: Boolean): PillExplanation = if (hasKey) DELETED else DELETED_BROKEN

        /** A TOTP code's level pill (totp-codes §10.3); [CODE_BROKEN] is selected by `!hasKey`, as [BROKEN]. */
        fun ofCode(level: SecurityLevel): PillExplanation = when (level) {
            SecurityLevel.STRONGBOX -> CODE_STRONGBOX
            SecurityLevel.TRUSTED_ENVIRONMENT -> CODE_TEE
            SecurityLevel.UNKNOWN_SECURE -> CODE_SECURE_HARDWARE
            SecurityLevel.SOFTWARE -> CODE_SOFTWARE
        }

        /** A trashed code's Deleted pill: a broken ghost cannot be restored (totp-codes M37). */
        fun ofCodeTrash(hasKey: Boolean): PillExplanation = if (hasKey) CODE_DELETED else CODE_DELETED_BROKEN

        /** A TOTP code's algorithm pill: its title is the algorithm's own label (`TotpAlgorithm.labelRes`). */
        fun ofAlgorithm(algorithm: TotpAlgorithm): PillExplanation = when (algorithm) {
            TotpAlgorithm.SHA1 -> CODE_SHA1
            TotpAlgorithm.SHA256 -> CODE_SHA256
            TotpAlgorithm.SHA512 -> CODE_SHA512
        }

        /** A TOTP code's origin pill (totp-codes §10.3, M44): its title is the origin's own label (`ShownOrigin.label`). */
        fun ofOrigin(origin: ShownOrigin): PillExplanation = when (origin) {
            ShownOrigin.CAMERA -> CODE_ORIGIN_CAMERA
            ShownOrigin.GALLERY -> CODE_ORIGIN_GALLERY
            ShownOrigin.SHARED -> CODE_ORIGIN_SHARED
            ShownOrigin.TYPED -> CODE_ORIGIN_TYPED
            ShownOrigin.IMPORTED -> CODE_ORIGIN_IMPORTED
        }
    }
}
