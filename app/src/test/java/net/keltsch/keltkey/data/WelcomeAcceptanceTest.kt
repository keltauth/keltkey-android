package net.keltsch.keltkey.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WelcomeAcceptanceTest {

    private class FakeStorage(val values: MutableMap<String, Any?> = mutableMapOf(), val fail: Boolean = false) :
        AcceptanceStorage {
        var writes = 0

        override fun snapshot(): Map<String, *> = HashMap(values)

        override fun write(acceptance: Acceptance): Boolean {
            writes++
            if (fail) return false
            values[KEY_ACCEPTED_AT] = acceptance.acceptedAt
            values[KEY_ACCEPTED_TEXT] = acceptance.acceptedText
            values[KEY_ACCEPTED_REFERENCE_HASH] = acceptance.acceptedReferenceHash
            return true
        }
    }

    private val hexHash = Regex("^[0-9a-f]{16}$")

    private fun record(at: Any? = 1000L, text: Any? = "statement", hash: Any? = REFERENCE): MutableMap<String, Any?> =
        mutableMapOf(KEY_ACCEPTED_AT to at, KEY_ACCEPTED_TEXT to text, KEY_ACCEPTED_REFERENCE_HASH to hash)

    private fun gate(storage: FakeStorage, reference: String = REFERENCE) = WelcomeAcceptance(storage) { reference }

    // --- Hash function

    @Test
    fun hashOfTheEmptyString() = assertHash("e3b0c44298fc1c14", "")

    @Test
    fun hashOfAbcFormatsNegativeBytesAsTwoDigits() = assertHash("ba7816bf8f01cfea", "abc")

    @Test
    fun hashUsesUtf8() = assertHash("aedc3f80989a6546", "Größe")

    private fun assertHash(expected: String, text: String) {
        val actual = conditionReferenceHash(text)
        assertEquals(expected, actual)
        assertTrue(actual, hexHash.matches(actual))
    }

    // --- Gate decision

    @Test
    fun anEmptyStoreIsNotAccepted() {
        val gate = gate(FakeStorage())
        assertNull(gate.stored)
        assertNull(gate.current)
    }

    @Test
    fun eachMissingValueShowsTheGate() {
        for (key in listOf(KEY_ACCEPTED_AT, KEY_ACCEPTED_TEXT, KEY_ACCEPTED_REFERENCE_HASH)) {
            val gate = gate(FakeStorage(record().apply { remove(key) }))
            assertNull(key, gate.stored)
            assertNull(key, gate.current)
        }
    }

    @Test
    fun malformedValuesShowTheGate() {
        val malformed = listOf(
            record(at = 1000), record(at = 0L), record(at = -1L),
            record(text = ""), record(text = "  "), record(text = 1000L),
            record(hash = 1000L), record(hash = "BA7816BF8F01CFEA"), record(hash = "ba7816bf8f01cfe"),
            record(hash = "ba7816bf8f01cfea0"), record(hash = "ba7816bf8f01cfeg"),
        )
        for (values in malformed) {
            val gate = gate(FakeStorage(values), reference = values[KEY_ACCEPTED_REFERENCE_HASH] as? String ?: REFERENCE)
            assertNull(values.toString(), gate.stored)
            assertNull(values.toString(), gate.current)
        }
    }

    @Test
    fun aMainEraRecordShowsTheGate() {
        val gate = gate(FakeStorage(mutableMapOf(KEY_ACCEPTED_AT to 1000L)))
        assertNull(gate.stored)
        assertNull(gate.current)
    }

    @Test
    fun aMismatchShowsTheGateAndKeepsTheRecord() {
        val storage = FakeStorage(record(hash = OLD))
        val before = HashMap(storage.values)
        val gate = gate(storage, reference = NEW)
        assertNull(gate.current)
        assertEquals(Acceptance(1000L, "statement", OLD), gate.stored)
        assertEquals(before, storage.values)
        assertEquals(0, storage.writes)
    }

    @Test
    fun aMatchPasses() {
        assertEquals(Acceptance(1000L, "statement", REFERENCE), gate(FakeStorage(record())).current)
    }

    // --- Accept

    @Test
    fun acceptingWritesAllThreeValuesInOneWrite() {
        val storage = FakeStorage()
        val result = gate(storage).accept("text", 1000L)
        assertEquals(1, storage.writes)
        assertEquals(record(at = 1000L, text = "text"), storage.values)
        assertEquals(AcceptResult(Acceptance(1000L, "text", REFERENCE), writeFailed = false), result)
    }

    @Test
    fun acceptingAfterAMismatchOverwritesTheRecord() {
        val storage = FakeStorage(record(hash = OLD))
        val gate = gate(storage, reference = NEW)
        gate.accept("new", 5000L)
        assertEquals(1, storage.writes)
        assertEquals(Acceptance(5000L, "new", NEW), gate.current)
    }

    @Test
    fun acceptingWhileCurrentKeepsTheRecord() {
        val storage = FakeStorage(record())
        val result = gate(storage).accept("other", 5000L)
        assertEquals(0, storage.writes)
        assertEquals(AcceptResult(Acceptance(1000L, "statement", REFERENCE), writeFailed = false), result)
    }

    @Test
    fun aFailedWriteIsReported() {
        val storage = FakeStorage(fail = true)
        val result = gate(storage).accept("text", 1000L)
        assertEquals(1, storage.writes)
        assertEquals(AcceptResult(Acceptance(1000L, "text", REFERENCE), writeFailed = true), result)
    }

    private companion object {
        const val REFERENCE = "0123456789abcdef"
        const val OLD = "0000000000000001"
        const val NEW = "0000000000000002"
    }
}
