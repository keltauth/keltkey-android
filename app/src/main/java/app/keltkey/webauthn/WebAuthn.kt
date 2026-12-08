package app.keltkey.webauthn

import java.nio.ByteBuffer
import java.util.UUID

object WebAuthn {
    /**
     * KeltKey AAGUID. Generated once (random UUIDv4) on 2026-10-10.
     * NEVER change it: relying parties may use it to name the authenticator.
     */
    val AAGUID: UUID = UUID.fromString("a3b129e7-c506-4636-93af-f263c305f1dd")

    /** [AAGUID] as 16 bytes, big-endian most-significant half then least-significant half. */
    val AAGUID_BYTES: ByteArray
        get() = aaguidBytes(AAGUID)

    /** [uuid] as 16 bytes, big-endian most-significant half then least-significant half (insecure-build T9). */
    fun aaguidBytes(uuid: UUID): ByteArray = ByteBuffer.allocate(16)
        .putLong(uuid.mostSignificantBits)
        .putLong(uuid.leastSignificantBits)
        .array()

    const val COSE_ALG_ES256 = -7
    const val CREDENTIAL_ID_LENGTH = 32
}

/**
 * Authenticator-data flag bits. KeltKey never sets [BE] or [BS] (keys are device-bound and
 * never backed up); those constants exist only so tests can assert they stay 0.
 */
object AuthenticatorFlags {
    const val UP = 0x01
    const val UV = 0x04
    const val BE = 0x08
    const val BS = 0x10
    const val AT = 0x40
    const val ED = 0x80
}
