package net.keltsch.keltkey.favicon

import java.io.ByteArrayOutputStream
import java.io.InputStream

internal sealed interface ReadResult {
    class Bytes(val bytes: ByteArray) : ReadResult

    data object TooLarge : ReadResult

    data object TimeBudget : ReadResult
}

private const val CHUNK = 8192

/**
 * Reads [input] in chunks of up to 8 KB, as DigitalAssetLinks does.
 * truncate = true:  never requests more than [maxBytes] in total; at [maxBytes] it stops and returns Bytes.
 * truncate = false: reads up to maxBytes + 1 bytes; byte maxBytes + 1 arriving → TooLarge.
 * After every read() call, including one that returned 0 bytes: clock() >= deadlineMillis → TimeBudget.
 * End of stream → Bytes (possibly empty). IOException propagates to the caller.
 */
internal fun readAtMost(
    input: InputStream,
    maxBytes: Int,
    truncate: Boolean,
    deadlineMillis: Long,
    clock: () -> Long,
): ReadResult {
    val limit = if (truncate) maxBytes else maxBytes + 1
    val out = ByteArrayOutputStream()
    val buf = ByteArray(CHUNK)
    var total = 0
    while (true) {
        if (total >= limit) break
        val n = input.read(buf, 0, minOf(CHUNK, limit - total))
        if (n < 0) break
        if (clock() >= deadlineMillis) return ReadResult.TimeBudget
        out.write(buf, 0, n)
        total += n
        if (!truncate && total > maxBytes) return ReadResult.TooLarge
    }
    return ReadResult.Bytes(out.toByteArray())
}
