package net.keltsch.keltkey.webauthn

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec

class CoseKeyTest {
    private val x = ByteArray(32) { (it + 1).toByte() }        // 0x01..0x20
    private val y = ByteArray(32) { (it + 0x21).toByte() }     // 0x21..0x40

    @Test
    fun fixedCoordinatesEncodeExactly() {
        val expected = "a5" + "0102" + "0326" + "2001" + "215820" + x.hex() + "225820" + y.hex()
        val actual = CoseKey.ec2P256(x, y)
        assertEquals(77, actual.size)
        assertEquals(expected, actual.hex())
    }

    @Test
    fun ecPublicKeyRoundTrips() {
        val kp = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val pub = kp.public as ECPublicKey
        val cose = CoseKey.ec2P256(pub)
        assertEquals(77, cose.size)
        assertArrayEquals(CoseKey.unsigned32(pub.w.affineX), cose.copyOfRange(10, 42))
        assertArrayEquals(CoseKey.unsigned32(pub.w.affineY), cose.copyOfRange(45, 77))
        assertEquals(pub.w.affineX, BigInteger(1, cose.copyOfRange(10, 42)))
        assertEquals(pub.w.affineY, BigInteger(1, cose.copyOfRange(45, 77)))
    }

    @Test
    fun unsigned32PadsAndStripsSignByte() {
        assertArrayEquals(ByteArray(31) + byteArrayOf(1), CoseKey.unsigned32(BigInteger.ONE))
        val allFf = BigInteger(1, ByteArray(32) { 0xFF.toByte() })
        assertEquals(33, allFf.toByteArray().size)
        assertArrayEquals(ByteArray(32) { 0xFF.toByte() }, CoseKey.unsigned32(allFf))
    }

    @Test
    fun unsigned32RejectsOutOfRange() {
        assertThrows(IllegalArgumentException::class.java) { CoseKey.unsigned32(BigInteger.TWO.pow(256)) }
        assertThrows(IllegalArgumentException::class.java) { CoseKey.unsigned32(BigInteger.ONE.negate()) }
    }

    @Test
    fun wrongCoordinateLengthsThrow() {
        assertThrows(IllegalArgumentException::class.java) { CoseKey.ec2P256(ByteArray(31), y) }
        assertThrows(IllegalArgumentException::class.java) { CoseKey.ec2P256(x, ByteArray(33)) }
    }
}
