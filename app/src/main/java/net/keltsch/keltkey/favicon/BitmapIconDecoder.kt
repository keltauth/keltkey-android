package net.keltsch.keltkey.favicon

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream

/**
 * Decodes a downloaded favicon with the platform codecs (PNG, ICO via Skia — T1 — and whatever else
 * BitmapFactory reads), scales it down to fit 128×128 and re-encodes it as PNG (favicon-display-name
 * D12, T15, design §6.7). The only producer of [DecodedIcon]. Nothing here logs.
 */
class BitmapIconDecoder : IconDecoder {
    override fun decode(bytes: ByteArray): DecodedIcon? {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds) // ICO: the largest entry (T1)
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (!IconScaling.acceptable(w, h)) return null

            val options = BitmapFactory.Options().apply {
                inSampleSize = IconScaling.sampleSize(w, h)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
            val (tw, th) = IconScaling.targetSize(decoded.width, decoded.height)
            val scaled = if (tw != decoded.width || th != decoded.height) {
                decoded.scale(tw, th, filter = true)
            } else {
                decoded
            }
            try {
                val out = ByteArrayOutputStream()
                if (!scaled.compress(Bitmap.CompressFormat.PNG, 100, out)) return null
                return DecodedIcon(out.toByteArray(), scaled.width, scaled.height)
            } finally {
                if (scaled !== decoded) scaled.recycle()
                decoded.recycle()
            }
        } catch (e: RuntimeException) {
            return null
        }
    }
}
