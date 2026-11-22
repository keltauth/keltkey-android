package app.keltkey.verification

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The pure decision between policy and stub (signed-build-policy T6, design §6.1, §9). */
class PolicyAccessTest {

    private val developer = Developer("Jane Doe", "jane@example.org")
    private val first = "0".repeat(62) + "a1"
    private val second = "f".repeat(62) + "b2"
    private val third = "0123456789abcdef".repeat(4)

    private fun digest(hex: String): ByteArray = ByteArray(32) { hex.substring(2 * it, 2 * it + 2).toInt(16).toByte() }

    @Test
    fun emptyListIsTheStubWithoutAQuery() {
        val decision = decidePolicyAccess(developer, "") { fail("queried an empty list"); true }
        assertEquals(PolicyAccess.Stub(StubReason.NO_LIST), decision.access)
        assertEquals(0, decision.listed)
        assertNull(decision.error)
    }

    @Test
    fun noMatchIsNotListed() {
        val decision = decidePolicyAccess(developer, "$first,$second") { false }
        assertEquals(PolicyAccess.Stub(StubReason.NOT_LISTED), decision.access)
        assertEquals(emptyList<Int>(), decision.matched)
        assertEquals(2, decision.listed)
    }

    @Test
    fun secondEntryMatches() {
        val decision = decidePolicyAccess(developer, "$first,$second") { it.contentEquals(digest(second)) }
        assertEquals(PolicyAccess.Policy(developer), decision.access)
        assertEquals(listOf(2), decision.matched)
    }

    @Test
    fun everyEntryIsQueriedAfterAMatch() {
        val queried = mutableListOf<ByteArray>()
        val decision = decidePolicyAccess(developer, "$first,$second") { queried += it; true }
        assertEquals(listOf(1, 2), decision.matched)
        assertEquals(2, queried.size)
    }

    @Test
    fun emptyDeveloperValuesDoNotDecide() {
        val empty = Developer("", "")
        val decision = decidePolicyAccess(empty, first) { true }
        assertEquals(PolicyAccess.Policy(empty), decision.access)
    }

    @Test
    fun throwingQueryFailsClosed() {
        val thrown = RuntimeException("binder")
        val decision = decidePolicyAccess(developer, "$first,$second") { if (it.contentEquals(digest(first))) true else throw thrown }
        assertEquals(PolicyAccess.Stub(StubReason.CHECK_FAILED), decision.access)
        assertSame(thrown, decision.error)
    }

    @Test
    fun brokenListFailsClosed() {
        val decision = decidePolicyAccess(developer, first.uppercase()) { true }
        assertEquals(PolicyAccess.Stub(StubReason.CHECK_FAILED), decision.access)
        assertTrue(decision.error is IllegalArgumentException)
    }

    @Test
    fun parseCertificatesAcceptsTheJoinedList() {
        assertEquals(0, parseCertificates("").size)
        assertArrayEquals(digest(first), parseCertificates(first).single())
        val three = parseCertificates("$first,$second,$third")
        assertEquals(3, three.size)
        assertArrayEquals(digest(third), three[2])
    }

    @Test
    fun parseCertificatesRejectsMalformedItems() {
        for (bad in listOf(first.uppercase(), first.dropLast(1), "$first,")) {
            try {
                parseCertificates(bad)
                fail("accepted \"$bad\"")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message.orEmpty().isNotEmpty())
            }
        }
    }
}
