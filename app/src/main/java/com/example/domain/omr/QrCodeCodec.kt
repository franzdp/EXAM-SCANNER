package com.example.domain.omr

import android.graphics.Bitmap
import android.graphics.Color
import com.example.domain.scoring.SheetCodeGenerator
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

data class QrDecodeOutput(
    val payload: SheetCodeGenerator.ParsedQrPayload,
    val rawText: String,
    val centerXNorm: Float,
    val centerYNorm: Float
)

object QrCodeCodec {

    fun encodeMatrix(content: String): com.google.zxing.common.BitMatrix {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 0
        )
        return QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
    }

    fun generateQrBitmap(content: String, sizePx: Int = 256): Bitmap {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val offset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888)
    }

    fun decodeFromBitmap(bitmap: Bitmap, requireTopRightQuadrant: Boolean = false): QrDecodeOutput? {
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
        )
        val reader = QRCodeReader()

        val regions = if (requireTopRightQuadrant) {
            listOf(
                RegionSpec(0.70f, 0.04f, 0.905f, 0.22f),
                RegionSpec(0.50f, 0.0f, 0.91f, 0.45f)
            )
        } else {
            listOf(
                RegionSpec(0.70f, 0.04f, 0.905f, 0.22f),
                RegionSpec(0.50f, 0.0f, 0.91f, 0.45f),
                RegionSpec(0.0f, 0.0f, 1.0f, 0.48f),
                RegionSpec(0.0f, 0.0f, 1.0f, 1.0f)
            )
        }

        for (reg in regions) {
            val cropped = if (reg.isFull()) bitmap else cropNormalized(bitmap, reg)
            val cropW = cropped.width.toFloat().coerceAtLeast(1f)
            val cropH = cropped.height.toFloat().coerceAtLeast(1f)
            val decoded = tryDecodeSingle(reader, cropped, hints)
            if (cropped !== bitmap) cropped.recycle()
            if (decoded != null) {
                val parsed = SheetCodeGenerator.parseQrPayload(decoded.first)
                if (parsed != null) {
                    val pts = decoded.second
                    val cx = if (pts.isNotEmpty()) pts.map { it.x }.average().toFloat() / cropW else 0.5f
                    val cy = if (pts.isNotEmpty()) pts.map { it.y }.average().toFloat() / cropH else 0.5f
                    val fullX = reg.left + cx * (reg.right - reg.left)
                    val fullY = reg.top + cy * (reg.bottom - reg.top)
                    if (!requireTopRightQuadrant || (fullX >= 0.48f && fullY <= 0.48f)) {
                        return QrDecodeOutput(
                            payload = parsed,
                            rawText = decoded.first,
                            centerXNorm = fullX,
                            centerYNorm = fullY
                        )
                    }
                }
            }
        }
        return null
    }

    private data class RegionSpec(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        fun isFull() = left == 0f && top == 0f && right == 1f && bottom == 1f
    }

    private fun tryDecodeSingle(
        reader: QRCodeReader,
        bitmap: Bitmap,
        hints: Map<DecodeHintType, Any>
    ): Pair<String, Array<com.google.zxing.ResultPoint>>? {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return null
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = RGBLuminanceSource(w, h, pixels)

        for (binarizer in listOf(HybridBinarizer(source), GlobalHistogramBinarizer(source))) {
            val binary = BinaryBitmap(binarizer)
            val result = runCatching { reader.decode(binary, hints) }.getOrNull()
            reader.reset()
            if (result != null && !result.text.isNullOrBlank()) {
                return result.text to (result.resultPoints ?: emptyArray())
            }
        }
        return null
    }

    private fun cropNormalized(src: Bitmap, reg: RegionSpec): Bitmap {
        val x = (src.width * reg.left).toInt().coerceIn(0, src.width - 1)
        val y = (src.height * reg.top).toInt().coerceIn(0, src.height - 1)
        val w = (src.width * (reg.right - reg.left)).toInt().coerceIn(1, src.width - x)
        val h = (src.height * (reg.bottom - reg.top)).toInt().coerceIn(1, src.height - y)
        return Bitmap.createBitmap(src, x, y, w, h)
    }
}
