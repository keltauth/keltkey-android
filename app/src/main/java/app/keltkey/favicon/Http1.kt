package app.keltkey.favicon

import app.keltkey.net.GENERIC_USER_AGENT
import java.io.EOFException
import java.io.InputStream
import java.net.Inet6Address
import java.net.InetAddress
import java.net.ProtocolException
import java.net.URI
import java.util.zip.GZIPInputStream

/**
 * The HTTP/1.1 framing of [CheckedAddressHttpsGetter]: the request bytes, the response head and the
 * body framing (favicon-display-name T2, T14). The same request HttpsURLConnection sent: the generic
 * User-Agent, gzip with transparent decoding, no cookies; one request per connection. Nothing here logs.
 */
internal object Http1 {

    /** The longest response head, 1xx heads included, and the longest chunked trailer section. */
    private const val MAX_HEAD = 64 * 1024

    /** The longest chunk-size or chunk-end line. */
    private const val MAX_LINE = 8 * 1024

    /** GET [uri] with Host [uri]'s host; no port, because only 443 is allowed (UrlPolicy). */
    fun request(uri: URI): ByteArray {
        val ascii = URI(uri.toASCIIString())
        val path = ascii.rawPath.takeUnless { it.isNullOrEmpty() } ?: "/"
        val target = path + (ascii.rawQuery?.let { "?$it" } ?: "")
        return (
            "GET $target HTTP/1.1\r\n" +
                "Host: ${ascii.host}\r\n" +
                "User-Agent: $GENERIC_USER_AGENT\r\n" +
                "Accept-Encoding: gzip\r\n" +
                "Connection: close\r\n\r\n"
            ).toByteArray(Charsets.US_ASCII)
    }

    /** The proxy tunnel to exactly [address], port 443. */
    fun connect(address: InetAddress): ByteArray {
        val ip = address.hostAddress.orEmpty().substringBefore('%')
        val authority = (if (address is Inet6Address) "[$ip]" else ip) + ":443"
        return "CONNECT $authority HTTP/1.1\r\nHost: $authority\r\nUser-Agent: $GENERIC_USER_AGENT\r\n\r\n"
            .toByteArray(Charsets.US_ASCII)
    }

    class Head(val code: Int, private val headers: List<Pair<String, String>>) {
        /** The first value of [name], case-insensitive. */
        fun header(name: String): String? = headers.firstOrNull { it.first.equals(name, ignoreCase = true) }?.second

        fun headers(name: String): List<String> = headers.filter { it.first.equals(name, ignoreCase = true) }.map { it.second }
    }

    private class Limit(var left: Int)

    /**
     * Reads one response head byte by byte, so nothing after it is consumed (the CONNECT reply comes
     * before TLS). Skips 1xx heads; 101 is a ProtocolException, as is a malformed status line or a head
     * over 64 KB. End of stream inside the head is an EOFException.
     */
    fun readHead(input: InputStream): Head {
        val limit = Limit(MAX_HEAD)
        while (true) {
            val status = readLine(input, limit)
            val parts = status.split(' ', limit = 3)
            val code = parts.getOrNull(1)?.takeIf { it.length == 3 }?.toIntOrNull()
            if (!parts[0].startsWith("HTTP/") || code == null || code < 100) throw ProtocolException("status line")
            val headers = ArrayList<Pair<String, String>>()
            while (true) {
                val line = readLine(input, limit)
                if (line.isEmpty()) break
                if (line[0] == ' ' || line[0] == '\t') {
                    if (headers.isNotEmpty()) {
                        val (name, value) = headers.removeAt(headers.size - 1)
                        headers += name to "$value ${line.trim()}".trim()
                    }
                    continue
                }
                val colon = line.indexOf(':')
                if (colon <= 0) continue
                headers += line.substring(0, colon).trim() to line.substring(colon + 1).trim()
            }
            if (code == 101) throw ProtocolException("101")
            if (code in 100..199) continue
            return Head(code, headers)
        }
    }

    /** Content-Length when it is also the body's length after decoding; -1 otherwise. */
    fun declaredLength(head: Head): Long {
        val encoding = head.header("Content-Encoding")?.trim()
        if (!encoding.isNullOrEmpty() && !encoding.equals("identity", ignoreCase = true)) return -1
        if (head.header("Transfer-Encoding") != null) return -1
        return head.header("Content-Length")?.trim()?.toLongOrNull()?.takeIf { it >= 0 } ?: -1
    }

    /**
     * The body of [head], framed by chunked Transfer-Encoding, by Content-Length, or by the end of the
     * stream, in that order; a gzip Content-Encoding is decoded. Any other encoding passes through, as
     * HttpsURLConnection does. The caller caps the decoded bytes (readAtMost).
     */
    fun body(head: Head, input: InputStream): InputStream {
        val chunked = head.header("Transfer-Encoding")?.split(',')?.lastOrNull()?.trim()
            ?.equals("chunked", ignoreCase = true) == true
        val framed = when {
            chunked -> ChunkedInputStream(input)
            else -> contentLength(head)?.let { FixedLengthInputStream(input, it) } ?: input
        }
        val gzip = head.header("Content-Encoding")?.trim()?.equals("gzip", ignoreCase = true) == true
        return if (gzip) GZIPInputStream(framed) else framed
    }

    private fun contentLength(head: Head): Long? {
        val values = head.headers("Content-Length").map { it.trim() }.distinct()
        if (values.size > 1) throw ProtocolException("Content-Length")
        return values.firstOrNull()?.toLongOrNull()?.takeIf { it >= 0 }
    }

    /** One line without its CRLF or bare LF, ISO-8859-1. */
    private fun readLine(input: InputStream, limit: Limit): String {
        val sb = StringBuilder()
        while (true) {
            val c = input.read()
            if (c < 0) throw EOFException()
            if (--limit.left < 0) throw ProtocolException("head too large")
            if (c == '\n'.code) break
            sb.append(c.toChar())
        }
        if (sb.endsWith('\r')) sb.setLength(sb.length - 1)
        return sb.toString()
    }

    private class FixedLengthInputStream(private val input: InputStream, private var left: Long) : InputStream() {
        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xff
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (left == 0L) return -1
            if (len == 0) return 0
            val n = input.read(b, off, minOf(len.toLong(), left).toInt())
            if (n < 0) throw EOFException()
            left -= n
            return n
        }
    }

    private class ChunkedInputStream(private val input: InputStream) : InputStream() {
        private var left = 0L
        private var afterData = false
        private var done = false

        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xff
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (done) return -1
            if (len == 0) return 0
            if (left == 0L) {
                nextChunk()
                if (done) return -1
            }
            val n = input.read(b, off, minOf(len.toLong(), left).toInt())
            if (n < 0) throw EOFException()
            left -= n
            return n
        }

        private fun nextChunk() {
            if (afterData && readLine(input, Limit(MAX_LINE)).isNotEmpty()) throw ProtocolException("chunk end")
            afterData = true
            val size = readLine(input, Limit(MAX_LINE)).substringBefore(';').trim()
                .takeIf { it.isNotEmpty() && it.all { c -> c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F' } }
                ?.toLongOrNull(16) ?: throw ProtocolException("chunk size")
            if (size == 0L) {
                val trailers = Limit(MAX_HEAD)
                do {
                    val trailer = readLine(input, trailers) // dropped
                } while (trailer.isNotEmpty())
                done = true
            } else {
                left = size
            }
        }
    }
}
