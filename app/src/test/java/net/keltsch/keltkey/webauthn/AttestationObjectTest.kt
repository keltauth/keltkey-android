package net.keltsch.keltkey.webauthn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AttestationObjectTest {
    private val prefix = "a3" + "63666d74" + "646e6f6e65" + "6761747453746d74" + "a0" + "686175746844617461"

    @Test
    fun noneWithGetSizedAuthData() {
        val authData = ByteArray(37) { it.toByte() }
        val obj = AttestationObject.build(authData, AttestationStatement.None)
        assertEquals(prefix + "5825" + authData.hex(), obj.hex())
    }

    @Test
    fun noneWithCreateSizedAuthData() {
        val authData = ByteArray(164)
        val obj = AttestationObject.build(authData, AttestationStatement.None).hex()
        assertEquals(prefix + "58a4", obj.substring(0, prefix.length + 4))
    }

    @Test
    fun longAuthDataUsesTwoByteLength() {
        val obj = AttestationObject.build(ByteArray(300), AttestationStatement.None).hex()
        assertEquals(prefix + "59012c", obj.substring(0, prefix.length + 6))
    }

    // ------------------------------------------------------------ android-key

    private val androidKeyPrefix = "a3" + "63666d74" + "6b616e64726f69642d6b6579" + "6761747453746d74"

    @Test
    fun androidKeyByteExactVector() {
        val authData = ByteArray(37) { it.toByte() }
        val statement = AttestationStatement.AndroidKey(hex("010203"), listOf(hex("aa"), hex("bbcc"), hex("ddeeff")))
        val obj = AttestationObject.build(authData, statement)
        val expected = androidKeyPrefix +
            "a3" + "63616c67" + "26" + "63736967" + "43010203" + "63783563" + "83" + "41aa" + "42bbcc" + "43ddeeff" +
            "686175746844617461" + "5825" + authData.hex()
        assertEquals(expected, obj.hex())
    }

    @Test
    fun androidKeyRealisticLengthHeads() {
        val sig = ByteArray(71) { 1 }
        val cert = ByteArray(700) { 2 }
        val obj = AttestationObject.build(ByteArray(37), AttestationStatement.AndroidKey(sig, listOf(cert))).hex()
        val attStmtStart = androidKeyPrefix +
            "a3" + "63616c67" + "26" + "63736967" + "5847" + sig.hex() + "63783563" + "81" + "5902bc" + cert.hex()
        assertEquals(attStmtStart, obj.substring(0, attStmtStart.length))
    }

    @Test
    fun androidKeyPreservesX5cOrder() {
        val c1 = hex("c1")
        val c2 = hex("c2c2")
        val c3 = hex("c3c3c3")
        val statement = AttestationStatement.AndroidKey(hex("01"), listOf(c3, c1, c2))
        val encoded = Cbor.encode(statement.toCbor()).hex()
        assertEquals("63783563" + "83" + "43c3c3c3" + "41c1" + "42c2c2", encoded.substring(encoded.indexOf("63783563")))
    }

    @Test
    fun androidKeyStatementStartsWithAlgThenSig() {
        val statement = AttestationStatement.AndroidKey(hex("0102"), listOf(hex("aa")))
        assertEquals("android-key", statement.fmt)
        assertTrue(Cbor.encode(statement.toCbor()).hex().startsWith("a363616c672663736967"))
    }

    @Test
    fun androidKeyRejectsEmptyInputs() {
        assertThrows(IllegalArgumentException::class.java) {
            AttestationStatement.AndroidKey(ByteArray(0), listOf(hex("aa")))
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttestationStatement.AndroidKey(hex("01"), emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttestationStatement.AndroidKey(hex("01"), listOf(hex("aa"), ByteArray(0)))
        }
    }
}
