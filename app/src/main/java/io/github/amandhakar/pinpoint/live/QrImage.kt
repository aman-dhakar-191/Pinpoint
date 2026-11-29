package io.github.amandhakar.pinpoint.live

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** Draws a QR code, one pixel per module, to be scaled up without smoothing. */
object QrImage {
    /** Which modules of the QR code for [text] are dark, with a one-module margin. */
    fun matrix(text: String): BitMatrix? = runCatching {
        val hints = mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        )
        QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
    }.getOrNull()

    fun of(text: String): Bitmap? {
        val bits = matrix(text) ?: return null
        val pixels = IntArray(bits.width * bits.height) { i ->
            if (bits[i % bits.width, i / bits.width]) Color.BLACK else Color.WHITE
        }
        return Bitmap.createBitmap(pixels, bits.width, bits.height, Bitmap.Config.ARGB_8888)
    }
}
