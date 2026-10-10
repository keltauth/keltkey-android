package net.keltsch.keltkey.webauthn

import org.junit.Assert.assertEquals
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
}
