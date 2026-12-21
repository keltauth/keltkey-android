package app.keltkey.net

import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * A NAT64 prefix of an RFC 6052 length (nat64-network-prefix T1). Immutable; no I/O. The IPv4 address of an
 * address inside the prefix sits at the RFC 6052 position for the prefix's length; byte 8 and the suffix are not
 * read (nat64-network-prefix M6).
 */
class Nat64Prefix private constructor(private val bytes: ByteArray, val length: Int) {

    /** True when [address] is 16 bytes and its first [length] bits equal the prefix's. */
    fun contains(address: ByteArray): Boolean {
        if (address.size != 16) return false
        val full = length / 8
        for (i in 0 until full) if (address[i] != bytes[i]) return false
        val rest = length % 8
        if (rest == 0) return true
        val mask = (0xff shl (8 - rest)) and 0xff
        return (address[full].toInt() and mask) == (bytes[full].toInt() and mask)
    }

    /** A new 4-byte array: the bytes of [address] at the positions of RFC 6052 for [length]. Only for an address [contains] accepts. */
    fun embeddedIpv4(address: ByteArray): ByteArray = embeddedAt(address, length)

    override fun equals(other: Any?): Boolean = other is Nat64Prefix && length == other.length && bytes.contentEquals(other.bytes)

    override fun hashCode(): Int = 31 * bytes.contentHashCode() + length

    override fun toString(): String = "Nat64Prefix(${InetAddress.getByAddress(bytes).hostAddress}/$length)"

    companion object {
        val LENGTHS = listOf(32, 40, 48, 56, 64, 96)

        /** Null when [address] is not 16 bytes or [length] is not in [LENGTHS]. Copies [address] and clears the bits beyond [length]. */
        fun of(address: ByteArray, length: Int): Nat64Prefix? {
            if (address.size != 16 || length !in LENGTHS) return null
            val copy = address.copyOf()
            for (bit in length until 128) copy[bit / 8] = (copy[bit / 8].toInt() and (0x80 ushr (bit % 8)).inv()).toByte()
            return Nat64Prefix(copy, length)
        }

        /** The indexes of the embedded IPv4 address's 4 bytes for [length] (RFC 6052 §2.2). */
        private fun positions(length: Int): IntArray = when (length) {
            32 -> intArrayOf(4, 5, 6, 7)
            40 -> intArrayOf(5, 6, 7, 9)
            48 -> intArrayOf(6, 7, 9, 10)
            56 -> intArrayOf(7, 9, 10, 11)
            64 -> intArrayOf(9, 10, 11, 12)
            else -> intArrayOf(12, 13, 14, 15)
        }

        internal fun embeddedAt(address: ByteArray, length: Int): ByteArray =
            positions(length).let { p -> ByteArray(4) { address[p[it]] } }
    }
}

/** What one source says about the network's NAT64 prefixes (nat64-network-prefix M8). */
sealed interface Nat64Answer {
    /** The prefixes; empty when the source knows of none (M7). */
    class Prefixes(val prefixes: List<Nat64Prefix>) : Nat64Answer

    /** The prefixes cannot be determined (M16); [reason] is fixed text with at most an rcode or error code (T9). */
    class Unknown(val reason: String) : Nat64Answer
}

/** The two sources of known prefixes (M8). Each call asks again (M12, M13); implementations keep no state. */
interface Nat64Sources {
    /** The prefix Android reports for the active network (M9). No network request. */
    fun reported(): Nat64Answer

    /** KeltKey's AAAA query for ipv4only.arpa (M17). Blocking, at most [LOOKUP_WAIT_MS]. */
    fun found(): Nat64Answer
}

/** The thrown form of [Nat64Answer.Unknown]: the prefixes cannot be determined for [hostname]; no connection was made (M16, T7). */
class Nat64UnknownException(hostname: String, reason: String) : UnknownHostException("$hostname: $reason")

/** No prefix ([rawAddress] null) gives an empty answer; a 16-byte address with an RFC 6052 [length] gives that prefix; else Unknown (T3). */
internal fun reportedAnswer(rawAddress: ByteArray?, length: Int): Nat64Answer {
    if (rawAddress == null) return Nat64Answer.Prefixes(emptyList())
    val prefix = Nat64Prefix.of(rawAddress, length)
        ?: return Nat64Answer.Unknown("reported prefix of length $length")
    return Nat64Answer.Prefixes(listOf(prefix))
}

private val WELL_KNOWN = listOf(
    byteArrayOf(0xc0.toByte(), 0, 0, 0xaa.toByte()), // 192.0.0.170
    byteArrayOf(0xc0.toByte(), 0, 0, 0xab.toByte()), // 192.0.0.171
)

/** One `onAnswer` of the ipv4only.arpa query (M17, T2). */
internal fun ipv4OnlyAnswer(addresses: List<InetAddress>, rcode: Int): Nat64Answer {
    if (rcode != 0) return Nat64Answer.Unknown("ipv4only.arpa rcode $rcode")
    val found = LinkedHashSet<Nat64Prefix>()
    for (a in addresses) {
        val raw = a.address
        if (raw.size != 16) continue // a mapped AAAA record becomes an Inet4Address; the address rule judges that form
        val prefixes = Nat64Prefix.LENGTHS.mapNotNull { length ->
            val embedded = Nat64Prefix.embeddedAt(raw, length)
            if (WELL_KNOWN.any { it.contentEquals(embedded) }) Nat64Prefix.of(raw, length) else null
        }
        if (prefixes.isEmpty()) return Nat64Answer.Unknown("ipv4only.arpa AAAA without a well-known address")
        found += prefixes
    }
    return Nat64Answer.Prefixes(found.toList())
}

/** One `onError` of the ipv4only.arpa query: always Unknown, naming [code] (M17). */
@Suppress("UNUSED_PARAMETER")
internal fun ipv4OnlyError(code: Int): Nat64Answer = Nat64Answer.Unknown("ipv4only.arpa error $code")

/** Starts a query, which delivers at most one answer and returns its cancel action, and waits at most [waitMs] (T5). */
internal fun awaitAnswer(waitMs: Long, start: (deliver: (Nat64Answer) -> Unit) -> () -> Unit): Nat64Answer {
    val queue = ArrayBlockingQueue<Nat64Answer>(1)
    val cancel = try {
        start { queue.offer(it) }
    } catch (e: RuntimeException) {
        return Nat64Answer.Unknown("ipv4only.arpa ${e.javaClass.simpleName}")
    }
    fun cancelQuietly() {
        try {
            cancel()
        } catch (_: RuntimeException) {
        }
    }
    return try {
        queue.poll(waitMs, TimeUnit.MILLISECONDS) ?: run {
            cancelQuietly()
            Nat64Answer.Unknown("ipv4only.arpa no answer")
        }
    } catch (e: InterruptedException) {
        cancelQuietly()
        Thread.currentThread().interrupt()
        Nat64Answer.Unknown("ipv4only.arpa interrupted")
    }
}

internal const val LOOKUP_WAIT_MS = 5_000L
