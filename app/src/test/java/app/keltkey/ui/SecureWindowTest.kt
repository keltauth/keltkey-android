package app.keltkey.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SecureWindowTest {
    private val flags = mutableListOf<Boolean>()
    private val queue = ArrayDeque<() -> Unit>()
    private val window = SecureWindow({ flags += it }, { queue.addLast(it) })

    private fun commit() { while (queue.isNotEmpty()) queue.removeFirst()() }

    @Test
    fun aPendingClearIsDroppedByALaterSet() {
        window.set(true)
        window.set(false)
        window.set(true)
        commit()
        assertEquals(listOf(true), flags)
    }

    @Test
    fun aClearWaitsForTheCommit() {
        window.set(true)
        window.set(false)
        assertEquals(listOf(true), flags)
        commit()
        assertEquals(listOf(true, false), flags)
    }

    @Test
    fun aRepeatedClearSchedulesNothingNew() {
        window.set(true)
        window.set(false)
        window.set(false)
        assertEquals(1, queue.size)
    }

    @Test
    fun aRepeatedSetRaisesTheFlagOnce() {
        window.set(true)
        window.set(true)
        assertEquals(listOf(true), flags)
    }

    @Test
    fun raiseRunsThenOnceEvenAfterALaterSet() {
        var ran = 0
        window.raise { ran++ }
        window.set(false)
        commit()
        assertEquals(1, ran)
    }

    @Test
    fun aClearAfterRaiseHappensAfterItsCommit() {
        window.raise { }
        window.set(false)
        assertEquals(listOf(true), flags)
        commit()
        assertEquals(listOf(true, false), flags)
    }
}
