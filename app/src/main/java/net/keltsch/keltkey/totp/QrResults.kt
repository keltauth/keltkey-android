package net.keltsch.keltkey.totp

import com.google.zxing.Result
import com.google.zxing.ResultMetadataType

/**
 * The shared handling of a ZXing decode (totp-codes §6.5, §6.6, T22, T30), for the camera
 * ([QrAnalyzer]) and still pictures ([QrImageReader]). Pure, JVM-tested.
 */
object QrResults {
    /** Zeroes [result]'s raw bytes and every `BYTE_SEGMENTS` array, and returns its text. */
    fun takeText(result: Result): String {
        val text = result.text
        result.rawBytes?.fill(0)
        (result.resultMetadata?.get(ResultMetadataType.BYTE_SEGMENTS) as? List<*>)
            ?.forEach { (it as? ByteArray)?.fill(0) }
        return text
    }

    /** The luminance of an ARGB pixel, `(r + 2g + b) / 4`, as ZXing's `RGBLuminanceSource` computes it. */
    fun luminance(argb: Int): Byte {
        val r = (argb shr 16) and 0xff
        val g = (argb shr 8) and 0xff
        val b = argb and 0xff
        return ((r + 2 * g + b) / 4).toByte()
    }
}
