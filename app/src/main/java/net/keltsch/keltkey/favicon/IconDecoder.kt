package net.keltsch.keltkey.favicon

/** Raw image bytes → PNG at most 128×128, or null if not decodable / not acceptable. */
fun interface IconDecoder {
    fun decode(bytes: ByteArray): DecodedIcon?
}

/** A favicon ready to store: PNG bytes and their pixel size. A plain class because it holds a ByteArray. */
class DecodedIcon(val png: ByteArray, val width: Int, val height: Int)
