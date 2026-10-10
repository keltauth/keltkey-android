package net.keltsch.keltkey.webauthn

import java.math.BigInteger
import java.security.interfaces.ECPublicKey

/** COSE_Key encoding (RFC 9053) for EC2 P-256 / ES256 public keys. */
object CoseKey {
    private const val KTY = 1L
    private const val ALG = 3L
    private const val CRV = -1L
    private const val X = -2L
    private const val Y = -3L
    private const val KTY_EC2 = 2L
    private const val CRV_P256 = 1L

    /** `{1: 2, 3: -7, -1: 1, -2: x, -3: y}`, 77 bytes. [x] and [y] must be 32 bytes each. */
    fun ec2P256(x: ByteArray, y: ByteArray): ByteArray {
        require(x.size == 32 && y.size == 32) { "P-256 coordinates must be 32 bytes" }
        return Cbor.encode(
            CborValue.CborMap(
                listOf(
                    CborValue.int(KTY) to CborValue.int(KTY_EC2),
                    CborValue.int(ALG) to CborValue.int(WebAuthn.COSE_ALG_ES256.toLong()),
                    CborValue.int(CRV) to CborValue.int(CRV_P256),
                    CborValue.int(X) to CborValue.ByteString(x),
                    CborValue.int(Y) to CborValue.ByteString(y),
                ),
            ),
        )
    }

    fun ec2P256(pub: ECPublicKey): ByteArray = ec2P256(unsigned32(pub.w.affineX), unsigned32(pub.w.affineY))

    /** Big-endian, unsigned, left-zero-padded 32-byte form of [v]. */
    internal fun unsigned32(v: BigInteger): ByteArray {
        require(v.signum() >= 0 && v.bitLength() <= 256) { "Value out of range for 32 bytes" }
        var bytes = v.toByteArray()
        if (bytes.size > 32) bytes = bytes.copyOfRange(bytes.size - 32, bytes.size) // strip sign byte
        return ByteArray(32 - bytes.size) + bytes
    }
}
