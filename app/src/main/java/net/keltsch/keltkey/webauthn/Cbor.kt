package net.keltsch.keltkey.webauthn

import java.io.ByteArrayOutputStream

/** The CBOR data items KeltKey needs. No floats, tags, booleans, null or indefinite lengths. */
sealed interface CborValue {
    /** Major type 0. [value] must be >= 0. */
    data class UnsignedInt(val value: Long) : CborValue {
        init { require(value >= 0) { "UnsignedInt must be >= 0" } }
    }

    /** Major type 1, encoded with argument (-1 - value). [value] must be < 0. */
    data class NegativeInt(val value: Long) : CborValue {
        init { require(value < 0) { "NegativeInt must be < 0" } }
    }

    /** Major type 2. */
    class ByteString(val value: ByteArray) : CborValue

    /** Major type 3, UTF-8. */
    data class TextString(val value: String) : CborValue

    /** Major type 4. */
    data class CborArray(val items: List<CborValue>) : CborValue

    /** Major type 5. Encoded canonically: keys sorted bytewise by their encoding. */
    data class CborMap(val entries: List<Pair<CborValue, CborValue>>) : CborValue

    companion object {
        fun int(v: Long): CborValue = if (v >= 0) UnsignedInt(v) else NegativeInt(v)
    }
}

/** Hand-written canonical CBOR encoder (RFC 8949 §4.2.1 core deterministic encoding). */
object Cbor {
    fun encode(value: CborValue): ByteArray = ByteArrayOutputStream().also { write(it, value) }.toByteArray()

    private fun write(out: ByteArrayOutputStream, value: CborValue) {
        when (value) {
            is CborValue.UnsignedInt -> head(out, 0, value.value)
            is CborValue.NegativeInt -> head(out, 1, -1 - value.value)
            is CborValue.ByteString -> {
                head(out, 2, value.value.size.toLong())
                out.write(value.value)
            }
            is CborValue.TextString -> {
                val bytes = value.value.toByteArray(Charsets.UTF_8)
                head(out, 3, bytes.size.toLong())
                out.write(bytes)
            }
            is CborValue.CborArray -> {
                head(out, 4, value.items.size.toLong())
                value.items.forEach { write(out, it) }
            }
            is CborValue.CborMap -> {
                val encoded = value.entries
                    .map { (k, v) -> encode(k) to encode(v) }
                    .sortedWith { a, b -> compareBytes(a.first, b.first) }
                for (i in 1 until encoded.size) {
                    require(!encoded[i - 1].first.contentEquals(encoded[i].first)) { "Duplicate CBOR map key" }
                }
                head(out, 5, encoded.size.toLong())
                encoded.forEach { (k, v) -> out.write(k); out.write(v) }
            }
        }
    }

    /** Writes a head with the shortest argument form. [arg] is treated as an unsigned 64-bit value. */
    private fun head(out: ByteArrayOutputStream, major: Int, arg: Long) {
        val mt = major shl 5
        when {
            arg in 0..23 -> out.write(mt or arg.toInt())
            arg in 24..0xFF -> { out.write(mt or 24); writeBigEndian(out, arg, 1) }
            arg in 0x100..0xFFFF -> { out.write(mt or 25); writeBigEndian(out, arg, 2) }
            arg in 0x10000..0xFFFFFFFFL -> { out.write(mt or 26); writeBigEndian(out, arg, 4) }
            else -> { out.write(mt or 27); writeBigEndian(out, arg, 8) }
        }
    }

    private fun writeBigEndian(out: ByteArrayOutputStream, v: Long, bytes: Int) {
        for (i in bytes - 1 downTo 0) out.write(((v ushr (8 * i)) and 0xFF).toInt())
    }

    private fun compareBytes(a: ByteArray, b: ByteArray): Int {
        for (i in 0 until minOf(a.size, b.size)) {
            val c = (a[i].toInt() and 0xFF) - (b[i].toInt() and 0xFF)
            if (c != 0) return c
        }
        return a.size - b.size
    }
}
