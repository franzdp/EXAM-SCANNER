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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class QrDecodeOutput(
    val payload: SheetCodeGenerator.ParsedQrPayload,
    val rawText: String,
    val centerXNorm: Float,
    val centerYNorm: Float
)

object QrCodeCodec {

    private val decodeHints: Map<DecodeHintType, Any> = mapOf(
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
    )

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

    fun decodeSingleCrop(bitmap: Bitmap): QrDecodeOutput? {
        val reader = QRCodeReader()
        val decoded = tryDecodeSingle(reader, bitmap, decodeHints) ?: return null
        val parsed = SheetCodeGenerator.parseQrPayload(decoded.first) ?: return null
        val cropW = bitmap.width.toFloat().coerceAtLeast(1f)
        val cropH = bitmap.height.toFloat().coerceAtLeast(1f)
        val pts = decoded.second
        val cx = if (pts.isNotEmpty()) pts.map { it.x }.average().toFloat() / cropW else 0.5f
        val cy = if (pts.isNotEmpty()) pts.map { it.y }.average().toFloat() / cropH else 0.5f
        return QrDecodeOutput(
            payload = parsed,
            rawText = decoded.first,
            centerXNorm = cx,
            centerYNorm = cy
        )
    }

    fun decodeFromBitmap(bitmap: Bitmap, requireTopRightQuadrant: Boolean = false): QrDecodeOutput? {
        val reader = QRCodeReader()

        // Downscale ultra-large camera bitmaps slightly for faster, less noisy ZXing binarization
        val maxSide = max(bitmap.width, bitmap.height)
        val scanBitmap = if (maxSide > 1600) {
            val scale = 1400f / maxSide.toFloat()
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                (bitmap.height * scale).roundToInt().coerceAtLeast(1),
                true
            )
        } else bitmap

        try {
            val regions = if (requireTopRightQuadrant) {
                listOf(
                    RegionSpec(0.60f, 0.03f, 0.94f, 0.28f),
                    RegionSpec(0.45f, 0.0f, 0.96f, 0.45f)
                )
            } else {
                listOf(
                    RegionSpec(0.60f, 0.03f, 0.94f, 0.28f),
                    RegionSpec(0.45f, 0.0f, 0.96f, 0.45f),
                    RegionSpec(0.0f, 0.0f, 1.0f, 0.50f),
                    RegionSpec(0.0f, 0.0f, 1.0f, 1.0f)
                )
            }

            for (reg in regions) {
                val cropped = if (reg.isFull()) scanBitmap else cropNormalized(scanBitmap, reg)
                val cropW = cropped.width.toFloat().coerceAtLeast(1f)
                val cropH = cropped.height.toFloat().coerceAtLeast(1f)
                val decoded = tryDecodeSingle(reader, cropped, decodeHints)
                if (cropped !== scanBitmap) cropped.recycle()
                if (decoded != null) {
                    val parsed = SheetCodeGenerator.parseQrPayload(decoded.first)
                    if (parsed != null) {
                        val pts = decoded.second
                        val cx = if (pts.isNotEmpty()) pts.map { it.x }.average().toFloat() / cropW else 0.5f
                        val cy = if (pts.isNotEmpty()) pts.map { it.y }.average().toFloat() / cropH else 0.5f
                        val fullX = reg.left + cx * (reg.right - reg.left)
                        val fullY = reg.top + cy * (reg.bottom - reg.top)
                        if (!requireTopRightQuadrant || (fullX >= 0.45f && fullY <= 0.50f)) {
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
        } finally {
            if (scanBitmap !== bitmap) scanBitmap.recycle()
        }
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
        val w = min(src.width - x, (src.width * (reg.right - reg.left)).toInt().coerceAtLeast(1))
        val h = min(src.height - y, (src.height * (reg.bottom - reg.top)).toInt().coerceAtLeast(1))
        return Bitmap.createBitmap(src, x, y, w, h)
    }
}
