package net.keltsch.keltkey.totp

import android.os.Handler
import android.os.Looper
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.ChecksumException
import com.google.zxing.DecodeHintType
import com.google.zxing.FormatException
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ResultMetadataType
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The QR decoder on CameraX frames (totp-codes §6.5, T1, T22, R3.9), on the device only, with ZXing
 * core. Each frame's Y plane is copied row by row into one app-owned array, decoded, and the array is
 * zeroed in `finally`. After the first decode the result's raw bytes and byte segments are zeroed and
 * the text goes to [onText] once, on the main thread; every later frame is closed unread. ZXing's
 * internal copies (the binarized bit matrix) cannot be zeroed and are left to garbage collection. QR
 * codes are orientation-free, so frames are not rotated.
 */
class QrAnalyzer(private val onText: (String) -> Unit) : ImageAnalysis.Analyzer {
    private val delivered = AtomicBoolean(false)
    private val reader = QRCodeReader()
    private val hints = mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE))
    private val main = Handler(Looper.getMainLooper())
    private var buf = ByteArray(0)

    override fun analyze(image: ImageProxy) {
        if (delivered.get()) {
            image.close()
            return
        }
        try {
            val width = image.width
            val height = image.height
            if (buf.size != width * height) buf = ByteArray(width * height)
            val plane = image.planes[0]
            val src = plane.buffer
            val rowStride = plane.rowStride
            for (y in 0 until height) {
                src.position(y * rowStride)
                src.get(buf, y * width, width)
            }
            val source = PlanarYUVLuminanceSource(buf, width, height, 0, 0, width, height, false)
            val result = try {
                reader.decode(BinaryBitmap(HybridBinarizer(source)), hints)
            } catch (e: NotFoundException) {
                null                                            // no QR code in this frame
            } catch (e: ChecksumException) {
                null
            } catch (e: FormatException) {
                null
            }
            if (result != null && delivered.compareAndSet(false, true)) {
                val text = result.text
                result.rawBytes?.fill(0)
                (result.resultMetadata?.get(ResultMetadataType.BYTE_SEGMENTS) as? List<*>)
                    ?.forEach { (it as? ByteArray)?.fill(0) }
                main.post { onText(text) }
            }
        } finally {
            buf.fill(0)
            image.close()
        }
    }
}
