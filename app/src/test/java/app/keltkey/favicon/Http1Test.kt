package app.keltkey.favicon

import app.keltkey.net.GENERIC_USER_AGENT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.net.InetAddress
import java.net.ProtocolException
import java.net.URI
import java.util.zip.GZIPOutputStream

/** The request bytes, response head and body framing of [CheckedAddressHttpsGetter] (favicon-display-name T2, T14). */
class Http1Test {

    private fun stream(s: String) = ByteArrayInputStream(s.toByteArray(Charsets.ISO_8859_1))
    private fun ascii(b: ByteArray) = String(b, Charsets.US_ASCII)
    private fun InputStream.text() = String(readBytes(), Charsets.ISO_8859_1)

    private fun gzip(s: String): ByteArray =
        ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(s.toByteArray()) } }.toByteArray()

    private fun tail(head: String) = "Host: a.com\r\nUser-Agent: $GENERIC_USER_AGENT\r\nAccept-Encoding: gzip\r\nConnection: close\r\n\r\n"
        .let { head + it }

    // --- request

    @Test
    fun theRequestCarriesPathQueryAndTheFixedHeaders() {
        assertEquals(tail("GET /d/i.png?a=1&b=%20 HTTP/1.1\r\n"), ascii(Http1.request(URI("https://a.com/d/i.png?a=1&b=%20"))))
    }

    @Test
    fun anEmptyPathIsSlash() {
        assertEquals(tail("GET / HTTP/1.1\r\n"), ascii(Http1.request(URI("https://a.com"))))
    }

    @Test
    fun aNonAsciiPathIsPercentEncoded() {
        assertEquals(tail("GET /%C3%A4.png HTTP/1.1\r\n"), ascii(Http1.request(URI("https", "a.com", "/ä.png", null))))
    }

    @Test
    fun connectNamesTheCheckedAddressAndPort443() {
        assertEquals(
            "CONNECT 203.0.113.10:443 HTTP/1.1\r\nHost: 203.0.113.10:443\r\nUser-Agent: $GENERIC_USER_AGENT\r\n\r\n",
            ascii(Http1.connect(InetAddress.getByName("203.0.113.10"))),
        )
        assertEquals(
            "CONNECT [2001:db8:0:0:0:0:0:1]:443 HTTP/1.1\r\nHost: [2001:db8:0:0:0:0:0:1]:443\r\nUser-Agent: $GENERIC_USER_AGENT\r\n\r\n",
            ascii(Http1.connect(InetAddress.getByName("2001:db8::1"))),
        )
    }

    // --- head

    @Test
    fun statusAndHeadersAreReadCaseInsensitive() {
        val head = Http1.readHead(stream("HTTP/1.1 302 Found\r\nlocation: /x\r\nX-A: 1\r\n folded\r\nX-A: 2\r\n\r\nbody"))
        assertEquals(302, head.code)
        assertEquals("/x", head.header("Location"))
        assertEquals("1 folded", head.header("x-a"))
        assertNull(head.header("Content-Length"))
    }

    @Test
    fun a100ContinueHeadIsSkippedAndABareLfIsAccepted() {
        val input = stream("HTTP/1.1 100 Continue\n\nHTTP/1.1 200 OK\nContent-Length: 2\n\nok")
        val head = Http1.readHead(input)
        assertEquals(200, head.code)
        assertEquals("2", head.header("content-length"))
        assertEquals("ok", input.text())
    }

    @Test
    fun aMalformedHeadIsAProtocolError() {
        for (s in listOf("HTTP/1.1 20 OK\r\n\r\n", "ICY 200 OK\r\n\r\n", "HTTP/1.1 abc\r\n\r\n", "HTTP/1.1 101 Switching\r\n\r\n")) {
            assertThrows(s, ProtocolException::class.java) { Http1.readHead(stream(s)) }
        }
        assertThrows(ProtocolException::class.java) {
            Http1.readHead(stream("HTTP/1.1 200 OK\r\nX: ${"a".repeat(64 * 1024)}\r\n\r\n"))
        }
    }

    @Test
    fun theEndOfStreamInsideTheHeadIsAnEofError() {
        assertThrows(EOFException::class.java) { Http1.readHead(stream("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n")) }
    }

    // --- body

    @Test
    fun aFixedLengthBodyStopsAfterItsLength() {
        val input = stream("HTTP/1.1 200 OK\r\nContent-Length: 3\r\n\r\nabcdef")
        val head = Http1.readHead(input)
        assertEquals(3L, Http1.declaredLength(head))
        assertEquals("abc", Http1.body(head, input).text())
        assertEquals("def", input.text())
    }

    @Test
    fun aShortFixedLengthBodyAndDifferingLengthsAreErrors() {
        val short = stream("HTTP/1.1 200 OK\r\nContent-Length: 5\r\n\r\nab")
        val head = Http1.readHead(short)
        assertThrows(EOFException::class.java) { Http1.body(head, short).readBytes() }
        val twice = stream("HTTP/1.1 200 OK\r\nContent-Length: 5\r\nContent-Length: 6\r\n\r\nabcdef")
        assertThrows(ProtocolException::class.java) { Http1.body(Http1.readHead(twice), twice) }
    }

    @Test
    fun aChunkedBodyWithAnExtensionAndATrailerIsDecoded() {
        val input = stream("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n3;x=y\r\nabc\r\nA\r\n0123456789\r\n0\r\nT: 1\r\n\r\nnext")
        val head = Http1.readHead(input)
        assertEquals(-1L, Http1.declaredLength(head))
        assertEquals("abc0123456789", Http1.body(head, input).text())
        assertEquals("next", input.text())
    }

    @Test
    fun aBodyWithoutFramingRunsToTheEndOfTheStream() {
        val input = stream("HTTP/1.1 200 OK\r\n\r\nall of it")
        val head = Http1.readHead(input)
        assertEquals(-1L, Http1.declaredLength(head))
        assertEquals("all of it", Http1.body(head, input).text())
    }

    @Test
    fun aGzipBodyIsDecodedAlsoWhenChunked() {
        val z = gzip("IMG:zipped")
        val plain = ByteArrayInputStream(
            "HTTP/1.1 200 OK\r\nContent-Encoding: gzip\r\nContent-Length: ${z.size}\r\n\r\n".toByteArray() + z,
        )
        val head = Http1.readHead(plain)
        assertEquals(-1L, Http1.declaredLength(head))
        assertEquals("IMG:zipped", Http1.body(head, plain).text())

        val size = Integer.toHexString(z.size)
        val chunked = ByteArrayInputStream(
            "HTTP/1.1 200 OK\r\nContent-Encoding: gzip\r\nTransfer-Encoding: chunked\r\n\r\n$size\r\n".toByteArray() +
                z + "\r\n0\r\n\r\n".toByteArray(),
        )
        assertEquals("IMG:zipped", Http1.body(Http1.readHead(chunked), chunked).text())
    }
}
