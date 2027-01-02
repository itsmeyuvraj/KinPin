package com.yuvraj.messaging.kinpin.domain.qr

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

object QrCodeGenerator {
    fun generate(
        content: String,
        sizePx: Int = 512,
        foregroundColor: Int = Color.parseColor("#0A1F1E"),
        backgroundColor: Int = Color.WHITE
    ): Bitmap {
        val hints = mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val offset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[offset + x] = if (matrix.get(x, y)) foregroundColor else backgroundColor
            }
        }
        return Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        }
    }

    fun buildPinUri(pin: String, displayName: String = ""): String {
        val encodedName = displayName.trim().replace(" ", "%20")
        return "kinpin://add?pin=$pin&name=$encodedName"
    }

    private val URI_PIN_REGEX = Regex("[?&]pin=([A-Za-z0-9-]+)")

    fun extractPinFromPayload(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val candidate = URI_PIN_REGEX.find(trimmed)?.groupValues?.getOrNull(1) ?: trimmed
        val normalized = com.yuvraj.messaging.kinpin.domain.pin.PinGenerator.normalize(candidate)
        return if (com.yuvraj.messaging.kinpin.domain.pin.PinGenerator.isValid(normalized)) normalized else null
    }
}
