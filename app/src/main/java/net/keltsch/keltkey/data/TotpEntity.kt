package net.keltsch.keltkey.data

/** How a TOTP entry was added (totp-codes M3); always shown as a tag. Stored by name. */
enum class TotpOrigin { QR, TYPED, IMPORTED }
