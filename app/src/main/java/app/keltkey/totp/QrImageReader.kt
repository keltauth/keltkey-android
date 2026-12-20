package app.keltkey.totp

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.ChecksumException
import com.google.zxing.DecodeHintType
import com.google.zxing.FormatException
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.qrcode.QRCodeMultiReader
import com.google.zxing.qrcode.QRCodeReader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.ceil
import kotlin.math.max

/** What a still picture holds (totp-codes §6.6): a QR code's text, no QR code, or a picture that cannot be read. */
sealed interface PictureText {
    class Text(val text: String) : PictureText
    data object NoQr : PictureText
    data object Unreadable : PictureText
}

/** The longest side of a decoded picture (§6.6): a larger picture is decoded at a sample size that keeps it within. */
const val MAX_PICTURE_SIDE = 2560

/**
 * The QR decoder for still pictures (totp-codes §6.6, T30, R15; picture-reader-second-try M1, M2), with
 * ZXing core as the camera (totp-codes T1). [ImageDecoder] decodes into a mutable software bitmap whose
 * longest side is at most [MAX_PICTURE_SIDE]; its luminance is copied row by row into one app-owned array
 * and decoded with `QRCodeReader` and `TRY_HARDER` and, if that finds no code, with `QRCodeMultiReader`.
 * The row, the array and the bitmap are zeroed in `finally`, the bitmap recycled, and the results' bytes
 * zeroed by [QrResults]. The URI, the picture and the text are never logged; a failure logs its
 * exception class only.
 */
class QrImageReader(private val resolver: ContentResolver) {
    suspend fun read(uri: Uri): PictureText = withContext(Dispatchers.IO) {
        try {
            val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE    // a hardware bitmap cannot be read
                decoder.isMutableRequired = true                      // eraseColor(0) needs a mutable bitmap
                decoder.memorySizePolicy = ImageDecoder.MEMORY_POLICY_LOW_RAM
                val side = max(info.size.width, info.size.height)
                decoder.setTargetSampleSize(ceil(side / MAX_PICTURE_SIDE.toDouble()).toInt().coerceAtLeast(1))
            }
            decode(bitmap)
        } catch (e: IOException) {                                    // includes ImageDecoder.DecodeException
            unreadable(e)
        } catch (e: SecurityException) {                              // a revoked read grant
            unreadable(e)
        } catch (e: IllegalArgumentException) {
            unreadable(e)
        } catch (e: OutOfMemoryError) {
            unreadable(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {                               // anything a foreign provider throws
            unreadable(e)
        }
    }

    private fun decode(bitmap: Bitmap): PictureText {
        var row = IntArray(0)
        var buf = ByteArray(0)
        try {
            val width = bitmap.width
            val height = bitmap.height
            row = IntArray(width)
            buf = ByteArray(width * height)
            for (y in 0 until height) {
                bitmap.getPixels(row, 0, width, 0, y, width, 1)
                val offset = y * width
                for (x in 0 until width) buf[offset + x] = QrResults.luminance(row[x])
            }
            return decodeLuminance(buf, width, height)
        } finally {
            row.fill(0)
            buf.fill(0)
            bitmap.eraseColor(0)
            bitmap.recycle()
        }
    }

    private fun unreadable(e: Throwable): PictureText {
        Log.w(TAG, "Receive: picture unreadable (${e.javaClass.simpleName})")
        return PictureText.Unreadable
    }

    private companion object {
        const val TAG = "KeltKey"
    }
}

private val pictureHints = mapOf(
    DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
    DecodeHintType.TRY_HARDER to true,
)

/**
 * The QR code in a picture's [luminance], one byte per pixel, row by row, [width] × [height] (totp-codes §6.6):
 * `QRCodeReader` with `HybridBinarizer` and `TRY_HARDER` and, when that finds no code, a second try with
 * `QRCodeMultiReader` on the same binarized bitmap and hints, whose first result is taken (picture-reader-second-try
 * M1, M2, T1, T3). The caller owns and zeroes [luminance]; every result's bytes are zeroed by [QrResults]. Pure,
 * JVM-tested.
 */
internal fun decodeLuminance(luminance: ByteArray, width: Int, height: Int): PictureText {
    val source = PlanarYUVLuminanceSource(luminance, width, height, 0, 0, width, height, false)
    val bitmap = BinaryBitmap(HybridBinarizer(source))
    val first = try {
        QRCodeReader().decode(bitmap, pictureHints)
    } catch (e: NotFoundException) {
        null
    } catch (e: ChecksumException) {
        null
    } catch (e: FormatException) {
        null
    }
    if (first != null) return PictureText.Text(QrResults.takeText(first))
    val results = try {
        QRCodeMultiReader().decodeMultiple(bitmap, pictureHints)
    } catch (e: NotFoundException) {
        return PictureText.NoQr
    } catch (e: ChecksumException) {
        return PictureText.NoQr
    } catch (e: FormatException) {
        return PictureText.NoQr
    }
    return QrResults.takeFirstText(results)?.let { PictureText.Text(it) } ?: PictureText.NoQr
}
