package com.fams.app.ui.components

import android.graphics.Bitmap
import android.graphics.Color
import com.itextpdf.text.pdf.qrcode.QRCodeWriter

/**
 * Generates a scannable QR code Bitmap using the bundled iTextG QRCodeWriter.
 */
object QrCodeGenerator {
    fun generateBitmap(content: String, sizePx: Int = 512): Bitmap? {
        if (content.isBlank()) return null
        return runCatching {
            val matrix = QRCodeWriter().encode(content, sizePx, sizePx)
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (matrix.get(x, y).toInt() == 0) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        }.getOrNull()
    }
}
