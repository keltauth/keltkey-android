package app.keltkey.totp

import com.google.zxing.Result
import com.google.zxing.ResultMetadataType

/**
 * The shared handling of a ZXing decode (totp-codes §6.5, §6.6, T22, T30; picture-reader-second-try T2), for the camera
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

    /**
     * Zeroes every result of [results] as [takeText] does, and returns the first one's text, or null if there is
     * none (picture-reader-second-try M2, T2).
     */
    fun takeFirstText(results: Array<Result>): String? = results.map { takeText(it) }.firstOrNull()

    /**
     * The luminance of a non-premultiplied ARGB pixel (as `Bitmap.getPixels` returns them), `(r + 2g + b) / 4`
     * as ZXing's `RGBLuminanceSource` computes it, after blending the pixel onto white: a transparent
     * background then reads as white, so a dark QR code on a transparent picture decodes. Opaque pixels
     * are unchanged.
     */
    fun luminance(argb: Int): Byte {
        val a = (argb ushr 24) and 0xff
        val r = onWhite((argb shr 16) and 0xff, a)
        val g = onWhite((argb shr 8) and 0xff, a)
        val b = onWhite(argb and 0xff, a)
        return ((r + 2 * g + b) / 4).toByte()
    }

    /** [c] at opacity [a] over white. */
    private fun onWhite(c: Int, a: Int): Int = (c * a + 255 * (255 - a) + 127) / 255
}
