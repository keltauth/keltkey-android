package app.keltkey.totp

import java.util.Base64

/**
 * One account of a Google Authenticator export. [secret] is set only for a valid TOTP account
 * ([kind] [Kind.TOTP]). Every other account carries no secret; its [kind] names the one reason it is
 * not imported, in the parser's check order (import-confirmation T9, §2.1): [Kind.HOTP] (counter-based),
 * [Kind.UNKNOWN_TYPE], [Kind.UNSUPPORTED_ALGORITHM], [Kind.UNSUPPORTED_DIGITS], [Kind.BAD_SECRET]
 * (no secret, or one outside 8–64 bytes).
 */
class MigrationEntry(
    val kind: Kind,
    val secret: TotpSecret?,
    val issuer: String,
    val userName: String,
    val algorithm: TotpAlgorithm,
    val digits: Int,
) {
    enum class Kind { TOTP, HOTP, UNKNOWN_TYPE, UNSUPPORTED_ALGORITHM, UNSUPPORTED_DIGITS, BAD_SECRET }

    /** The format carries no period (§6.3). */
    val periodSeconds: Int get() = OtpAuthUri.DEFAULT_PERIOD
}

/**
 * One QR code of an export: its accounts and its place in the batch (a single code: size 1, index 0).
 *
 * [batchSize], [batchIndex] and [batchId] are **intentionally 64-bit**, not by accident. The schema declares
 * them `int32`, but on the wire they are varints that can carry 64 bits, and a crafted QR code can send any
 * value. Narrowing them to `Int` after the range check let a value such as 4294967298 pass as 2, so an export
 * could count as complete with a part missing, and two different batch ids could collide. Keeping the values
 * as read makes the range check in [MigrationPayload] hold for every part. The 32-bit range binds whoever
 * creates an export; KeltKey only reads exports, so reading the full varint does not violate the format.
 */
class MigrationPart(val entries: List<MigrationEntry>, val batchSize: Long, val batchIndex: Long, val batchId: Long) {
    /**
     * Whether this part identifies a batch that can be tracked (§7.3): it has a `batch_id` or belongs to
     * several codes. A single code without a `batch_id` (0, the protobuf default) cannot be told apart
     * from any other such export, so tracking it would report every later one as a duplicate.
     */
    val isTrackable: Boolean get() = batchId != 0L || batchSize > 1
}

/**
 * Reader of `otpauth-migration://offline?data=…` (totp-codes §6.3): a hand-written protobuf reader
 * for the fields of `MigrationPayload` and `OtpParameters` that KeltKey uses. The base64 text and
 * the decoded payload are held in arrays that are zeroed when parsing ends. An account's secret is
 * copied into its own array only once the account is known to be a valid TOTP account with a
 * secret of 8–64 bytes, so a rejected account (HOTP, invalid, wrong length) never gets a copy.
 */
object MigrationPayload {
    private const val PREFIX = "otpauth-migration://offline?"

    /** The part, or `null` if the text is not a well-formed export (the scan is then `InvalidTotp`). */
    fun parse(text: String): MigrationPart? {
        if (!text.startsWith(PREFIX, ignoreCase = true)) return null
        val ascii = dataParameter(text, PREFIX.length) ?: return null
        val payload = try {
            Base64.getDecoder().decode(ascii)
        } catch (e: IllegalArgumentException) {
            return null
        } finally {
            ascii.fill(0)
        }
        return try {
            readPayload(payload)
        } finally {
            payload.fill(0)
        }
    }

    /** The `data` value, percent-decoded, spaces as `+`, padded with `=`, as ASCII bytes. */
    private fun dataParameter(text: String, queryStart: Int): ByteArray? {
        var i = queryStart
        while (i < text.length) {
            val end = text.indexOf('&', i).let { if (it < 0) text.length else it }
            if (text.startsWith("data=", i)) return decodeData(text, i + 5, end)
            i = end + 1
        }
        return null
    }

    private fun decodeData(text: String, start: Int, end: Int): ByteArray? {
        val raw = ByteArray(end - start + 3)
        var n = 0
        var i = start
        while (i < end) {
            val c = text[i]
            val b = when (c) {
                '%' -> OtpAuthUri.hexByte(text, i + 1, end) ?: run {
                    raw.fill(0)
                    return null
                }
                else -> c.code
            }
            raw[n++] = (if (b == ' '.code) '+'.code else b).toByte()
            i += if (c == '%') 3 else 1
        }
        while (n % 4 != 0) raw[n++] = '='.code.toByte()
        val result = raw.copyOf(n)
        raw.fill(0)
        return result
    }

    private class Malformed : Exception()

    private class Reader(val buf: ByteArray, var pos: Int, val end: Int) {
        fun atEnd() = pos >= end

        fun varint(): Long {
            var result = 0L
            var shift = 0
            while (shift < 64) {
                if (pos >= end) throw Malformed()
                val b = buf[pos++].toInt()
                result = result or ((b and 0x7f).toLong() shl shift)
                if (b and 0x80 == 0) return result
                shift += 7
            }
            throw Malformed()
        }

        /** Start of a length-delimited field's content; [pos] moves past it. */
        fun lengthDelimited(): IntRange {
            val length = varint()
            if (length < 0 || length > end - pos) throw Malformed()
            val start = pos
            pos += length.toInt()
            return start until pos
        }

        fun skip(wireType: Int) {
            when (wireType) {
                0 -> varint()
                1 -> fixed(8)
                2 -> lengthDelimited()
                5 -> fixed(4)
                else -> throw Malformed()
            }
        }

        private fun fixed(size: Int) {
            if (end - pos < size) throw Malformed()
            pos += size
        }
    }

    private fun readPayload(payload: ByteArray): MigrationPart? {
        val entries = ArrayList<MigrationEntry>()
        try {
            var batchSize = 0L
            var batchIndex = 0L
            var batchId = 0L
            val r = Reader(payload, 0, payload.size)
            while (!r.atEnd()) {
                val tag = r.varint()
                val field = (tag ushr 3).toInt()
                val wireType = (tag and 7).toInt()
                when {
                    field == 1 && wireType == 2 -> entries += readAccount(payload, r.lengthDelimited())
                    field == 3 && wireType == 0 -> batchSize = r.varint()
                    field == 4 && wireType == 0 -> batchIndex = r.varint()
                    field == 5 && wireType == 0 -> batchId = r.varint()
                    else -> r.skip(wireType)
                }
            }
            // Kept as 64-bit on purpose (see MigrationPart): no narrowing after this check.
            val single = batchSize < 1 || batchIndex !in 0 until batchSize
            return MigrationPart(
                entries,
                batchSize = if (single) 1L else batchSize,
                batchIndex = if (single) 0L else batchIndex,
                batchId = batchId,
            )
        } catch (e: Malformed) {
            entries.forEach { it.secret?.destroy() }
            return null
        }
    }

    private fun readAccount(payload: ByteArray, range: IntRange): MigrationEntry {
        var secret: IntRange? = null // copied only once the account is known to be a valid TOTP account
        var name = ""
        var issuer = ""
        var algorithm = 0L
        var digits = 0L
        var type = 0L
        val r = Reader(payload, range.first, range.last + 1)
        while (!r.atEnd()) {
            val tag = r.varint()
            val field = (tag ushr 3).toInt()
            val wireType = (tag and 7).toInt()
            when {
                field == 1 && wireType == 2 -> secret = r.lengthDelimited()
                field == 2 && wireType == 2 -> name = string(payload, r.lengthDelimited())
                field == 3 && wireType == 2 -> issuer = string(payload, r.lengthDelimited())
                field == 4 && wireType == 0 -> algorithm = r.varint()
                field == 5 && wireType == 0 -> digits = r.varint()
                field == 6 && wireType == 0 -> type = r.varint()
                else -> r.skip(wireType)
            }
        }
        val cleanIssuer = EntryText.clean(issuer, EntryText.MAX_ISSUER)
        val user = if (issuer.isNotEmpty() && name.startsWith("$issuer:")) name.substring(issuer.length + 1) else name
        val cleanUser = EntryText.clean(user, EntryText.MAX_USER_NAME)
        fun rejected(kind: MigrationEntry.Kind) =
            MigrationEntry(kind, null, cleanIssuer, cleanUser, TotpAlgorithm.SHA1, OtpAuthUri.DEFAULT_DIGITS)
        when (type) {
            1L -> return rejected(MigrationEntry.Kind.HOTP)
            2L -> Unit
            else -> return rejected(MigrationEntry.Kind.UNKNOWN_TYPE)
        }
        val alg = when (algorithm) {
            0L, 1L -> TotpAlgorithm.SHA1
            2L -> TotpAlgorithm.SHA256
            3L -> TotpAlgorithm.SHA512
            else -> return rejected(MigrationEntry.Kind.UNSUPPORTED_ALGORITHM)
        }
        val digitCount = when (digits) {
            0L, 1L -> 6
            2L -> 8
            else -> return rejected(MigrationEntry.Kind.UNSUPPORTED_DIGITS)
        }
        val s = secret
        if (s == null || (s.last + 1 - s.first) !in OtpAuthUri.MIN_SECRET_BYTES..OtpAuthUri.MAX_SECRET_BYTES) {
            return rejected(MigrationEntry.Kind.BAD_SECRET)
        }
        val bytes = payload.copyOfRange(s.first, s.last + 1)
        return MigrationEntry(MigrationEntry.Kind.TOTP, TotpSecret(bytes, alg), cleanIssuer, cleanUser, alg, digitCount)
    }

    private fun string(payload: ByteArray, range: IntRange) =
        String(payload, range.first, range.last + 1 - range.first, Charsets.UTF_8)
}
