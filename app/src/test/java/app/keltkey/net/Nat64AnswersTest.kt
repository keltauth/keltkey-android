package app.keltkey.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** The answers of both prefix sources and the wait for the query (nat64-network-prefix M7, M16, M17, T2, T3, T5). */
class Nat64AnswersTest {

    /** The prefix, then the AAAA records a DNS64 with that prefix gives for `192.0.0.170` and `192.0.0.171`. */
    private class Answer(val prefix: String, val length: Int, val with170: String, val with171: String)

    private val answers = listOf(
        Answer("2a02:db8::", 32, "2a02:db8:c000:aa::", "2a02:db8:c000:ab::"),
        Answer("2a02:db8:100::", 40, "2a02:db8:1c0:0:aa::", "2a02:db8:1c0:0:ab::"),
        Answer("2a02:db8:48::", 48, "2a02:db8:48:c000:0:aa00::", "2a02:db8:48:c000:0:ab00::"),
        Answer("2a02:db8:56:5600::", 56, "2a02:db8:56:56c0:0:aa::", "2a02:db8:56:56c0:0:ab::"),
        Answer("2a02:db8:64:64::", 64, "2a02:db8:64:64:c0:0:aa00:0", "2a02:db8:64:64:c0:0:ab00:0"),
        Answer("2a02:db8:64::", 96, "2a02:db8:64::c000:aa", "2a02:db8:64::c000:ab"),
    )

    private fun ip(literal: String) = InetAddress.getByName(literal)

    private fun prefix(a: Answer) = Nat64Prefix.of(ip(a.prefix).address, a.length)!!

    private fun records(a: Answer) = listOf(ip("192.0.0.170"), ip("192.0.0.171"), ip(a.with170), ip(a.with171))

    private fun prefixes(answer: Nat64Answer): List<Nat64Prefix> = (answer as Nat64Answer.Prefixes).prefixes

    private fun reason(answer: Nat64Answer): String = (answer as Nat64Answer.Unknown).reason

    // --- the ipv4only.arpa answer

    @Test
    fun eachLengthGivesExactlyItsPrefix() {
        for (a in answers) assertEquals("${a.length}", listOf(prefix(a)), prefixes(ipv4OnlyAnswer(records(a), 0)))
    }

    @Test
    fun recordsOfTwoPrefixesGiveBoth() {
        val result = prefixes(ipv4OnlyAnswer(records(answers[0]) + records(answers[5]), 0))
        assertEquals(listOf(prefix(answers[0]), prefix(answers[5])), result)
    }

    @Test
    fun aRecordWithAWellKnownAddressAtTwoPositionsGivesBothPrefixes() {
        assertEquals(listOf(Nat64Prefix.of(ip("64:ff9b::").address, 96)), prefixes(ipv4OnlyAnswer(listOf(ip("64:ff9b::c000:aa")), 0)))
        val both = prefixes(ipv4OnlyAnswer(listOf(ip("2a02:db8:c000:aa::c000:aa")), 0))
        assertEquals(listOf(Nat64Prefix.of(ip("2a02:db8::").address, 32), Nat64Prefix.of(ip("2a02:db8:c000:aa::").address, 96)), both)
    }

    @Test
    fun noAaaaRecordIsNodataAndGivesNoPrefix() {
        assertTrue(prefixes(ipv4OnlyAnswer(emptyList(), 0)).isEmpty())
        assertTrue(prefixes(ipv4OnlyAnswer(listOf(ip("192.0.0.170")), 0)).isEmpty())
    }

    @Test
    fun everyRcodeButZeroCannotBeDetermined() {
        for (rcode in listOf(2, 3, 4, 5, 9)) {
            assertEquals("ipv4only.arpa rcode $rcode", reason(ipv4OnlyAnswer(emptyList(), rcode)))
        }
        assertEquals("ipv4only.arpa rcode 2", reason(ipv4OnlyAnswer(records(answers[5]), 2)))
    }

    @Test
    fun anAaaaRecordWithoutAWellKnownAddressCannotBeDetermined() {
        assertEquals("ipv4only.arpa AAAA without a well-known address", reason(ipv4OnlyAnswer(listOf(ip("2a02:db8:64::1")), 0)))
        assertTrue(ipv4OnlyAnswer(records(answers[5]) + ip("2a02:db8:64::1"), 0) is Nat64Answer.Unknown)
    }

    @Test
    fun everyErrorCodeCannotBeDetermined() {
        for (code in listOf(0, 1, 7)) assertEquals("ipv4only.arpa error $code", reason(ipv4OnlyError(code)))
    }

    // --- the reported prefix

    @Test
    fun noReportedPrefixGivesNoPrefix() {
        assertTrue(prefixes(reportedAnswer(null, 0)).isEmpty())
    }

    @Test
    fun eachRfc6052LengthOfTheReportedPrefixGivesThatPrefix() {
        for (a in answers) assertEquals("${a.length}", listOf(prefix(a)), prefixes(reportedAnswer(ip(a.prefix).address, a.length)))
    }

    @Test
    fun aReportedPrefixOfAnotherLengthOrWithFourBytesCannotBeDetermined() {
        assertTrue(reportedAnswer(ip("2a02:db8::").address, 72) is Nat64Answer.Unknown)
        assertTrue(reportedAnswer(byteArrayOf(10, 0, 0, 1), 96) is Nat64Answer.Unknown)
    }

    // --- the wait

    private val empty = Nat64Answer.Prefixes(emptyList())

    @Test
    fun anAnswerFromAnotherThreadInTimeIsReturned() {
        val result = awaitAnswer(2_000) { deliver ->
            val sender = Thread { Thread.sleep(10); deliver(empty) }
            sender.start()
            val noCancel: () -> Unit = { }
            noCancel
        }
        assertSame(empty, result)
    }

    @Test
    fun anAnswerInsideStartIsReturned() {
        assertSame(empty, awaitAnswer(2_000) { deliver -> deliver(empty); { } })
    }

    @Test
    fun noAnswerCannotBeDeterminedAndCancelsTheQuery() {
        val cancelled = AtomicInteger()
        val result = awaitAnswer(100) { { cancelled.incrementAndGet() } }
        assertEquals("ipv4only.arpa no answer", reason(result))
        assertEquals(1, cancelled.get())
    }

    @Test
    fun aStartThatThrowsCannotBeDetermined() {
        val result = awaitAnswer(100) { throw SecurityException("no") }
        assertEquals("ipv4only.arpa SecurityException", reason(result))
    }

    @Test
    fun anInterruptCannotBeDeterminedAndKeepsTheFlag() {
        val cancelled = AtomicInteger()
        var result: Nat64Answer? = null
        var flag = false
        val started = CountDownLatch(1)
        val thread = Thread {
            result = awaitAnswer(10_000) { started.countDown(); { cancelled.incrementAndGet() } }
            flag = Thread.currentThread().isInterrupted
        }
        thread.start()
        assertTrue(started.await(2, TimeUnit.SECONDS))
        thread.interrupt()
        thread.join(2_000)
        assertFalse(thread.isAlive)
        assertEquals("ipv4only.arpa interrupted", reason(result!!))
        assertTrue(flag)
        assertEquals(1, cancelled.get())
    }

    @Test
    fun aSecondAnswerIsDroppedAndDoesNotBlock() {
        val second = Nat64Answer.Unknown("second")
        val result = awaitAnswer(2_000) { deliver -> deliver(empty); deliver(second); { } }
        assertSame(empty, result)
    }
}
