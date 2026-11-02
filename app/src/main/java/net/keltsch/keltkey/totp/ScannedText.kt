package net.keltsch.keltkey.totp

import net.keltsch.keltkey.data.TotpChannel

/** What a scanned QR text is (totp-codes §6.4). The text itself is never logged or shown. */
sealed interface ScannedText {
    class Totp(val source: TotpSource) : ScannedText

    data object Hotp : ScannedText

    class Migration(val part: MigrationPart) : ScannedText

    /** An `otpauth://` or `otpauth-migration://` text that failed to parse. */
    data object InvalidTotp : ScannedText

    /** Anything else. */
    data object NotTotp : ScannedText

    companion object {
        /** The same rules for a camera scan, a decoded picture and a link; [channel] only reaches [TotpSource]. */
        fun classify(text: String, channel: TotpChannel): ScannedText = when {
            text.startsWith("otpauth://", ignoreCase = true) -> when (val p = OtpAuthUri.parse(text, channel)) {
                is ParsedUri.Totp -> Totp(p.source)
                ParsedUri.Hotp -> Hotp
                is ParsedUri.Invalid -> InvalidTotp
            }
            text.startsWith("otpauth-migration://", ignoreCase = true) ->
                MigrationPayload.parse(text)?.let { Migration(it) } ?: InvalidTotp
            else -> NotTotp
        }
    }
}
