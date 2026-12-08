package com.example.domain.omr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import com.example.data.local.ExamEntity
import com.example.data.model.DetectedItemAnswer
import com.example.data.model.ReviewReason
import com.example.data.model.ScanSensitivity
import com.example.domain.scoring.SheetCodeGenerator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class AlignmentStatus {
    ALIGNED_4_CORNERS,
    ESTIMATED_3_CORNERS,
    NOT_FOUND
}

data class LiveFramePreviewStatus(
    val qrPayload: SheetCodeGenerator.ParsedQrPayload?,
    val cornersFoundCount: Int,
    val alignmentStatus: AlignmentStatus,
    val guidanceMessage: String,
    val meanLuminance: Float = 255f,
    val isClearFrame: Boolean = false
)

data class OmrScanOutput(
    val success: Boolean,
    val qrPayload: SheetCodeGenerator.ParsedQrPayload?,
    val alignmentStatus: AlignmentStatus,
    val detectedCorners: List<SheetPoint>,
    val rectifiedPreviewBitmap: Bitmap?,
    val detectedAnswers: List<DetectedItemAnswer>,
    val flaggedCount: Int,
    val errorMessage: String? = null
)

object OmrScannerEngine {

    private val ANGLE_COS = DoubleArray(16) { i -> cos(i * 2.0 * PI / 16.0) }
    private val ANGLE_SIN = DoubleArray(16) { i -> sin(i * 2.0 * PI / 16.0) }

    private data class GrayImage(
        val width: Int,
        val height: Int,
        val gray: IntArray,
        val integral: LongArray,
        val binary: ByteArray // 1 = dark, 0 = light
    )

    private data class CornerCandidate(
        val point: SheetPoint,
        val score: Float,
        val sizePx: Float
    )

    fun inspectLiveFrame(bitmap: Bitmap): LiveFramePreviewStatus {
        var qr = QrCodeCodec.decodeFromBitmap(bitmap)
        val grayImg = buildGrayAndBinary(bitmap, maxDim = 1150)
        val (meanLuma, sharpness) = measureLuminanceAndSharpness(grayImg)
        val corners = findCornerFiducials(grayImg, qr)
        val foundCount = corners.count { it != null }
        if (qr == null && foundCount == 4) {
            val scaleX = bitmap.width.toFloat() / grayImg.width.toFloat()
            val scaleY = bitmap.height.toFloat() / grayImg.height.toFloat()
            val fullCorners = corners.mapNotNull { pt ->
                pt?.let { SheetPoint(it.x * scaleX, it.y * scaleY) }
            }
            if (fullCorners.size == 4) {
                qr = tryDecodeRectifiedQr(
                    source = bitmap,
                    srcCorners = fullCorners,
                    canonicalFiducials = listOf(
                        OmrSheetLayout.TOP_LEFT_FIDUCIAL,
                        OmrSheetLayout.TOP_RIGHT_FIDUCIAL,
                        OmrSheetLayout.BOTTOM_LEFT_FIDUCIAL,
                        OmrSheetLayout.BOTTOM_RIGHT_FIDUCIAL
                    )
                )
            }
        }
        val status = when {
            foundCount == 4 -> AlignmentStatus.ALIGNED_4_CORNERS
            foundCount == 3 -> AlignmentStatus.ESTIMATED_3_CORNERS
            else -> AlignmentStatus.NOT_FOUND
        }
        val isClear = foundCount == 4 && qr != null && sharpness >= 4.2f && meanLuma >= 42f
        val msg = when {
            foundCount < 3 -> if (meanLuma < 85f) "Low light — turning on light, fit 4 corners" else "Fit all 4 corner squares inside the A4 frame"
            qr == null && foundCount == 4 -> "4/4 corners locked — hold steady to read QR"
            qr == null -> "3/4 corners found — bring 4th corner into A4 frame"
            foundCount == 3 -> "QR locked (${qr.payload.sheetCode}) — align 4th corner"
            isClear -> "Clear & Ready! Checking ${qr.payload.sheetCode}..."
            else -> "4/4 locked (${qr.payload.sheetCode}) — hold steady to focus"
        }
        return LiveFramePreviewStatus(
            qrPayload = qr?.payload,
            cornersFoundCount = foundCount,
            alignmentStatus = status,
            guidanceMessage = msg,
            meanLuminance = meanLuma,
            isClearFrame = isClear
        )
    }

    private fun measureLuminanceAndSharpness(img: GrayImage): Pair<Float, Float> {
        val sx = (img.width * 0.16f).roundToInt().coerceIn(0, img.width - 2)
        val ex = (img.width * 0.84f).roundToInt().coerceIn(sx + 2, img.width - 1)
        val sy = (img.height * 0.14f).roundToInt().coerceIn(0, img.height - 2)
        val ey = (img.height * 0.86f).roundToInt().coerceIn(sy + 2, img.height - 1)
        var lumaSum = 0L
        var diffSum = 0L
        var count = 0L
        val step = 6
        var y = sy
        while (y < ey) {
            val rowOff = y * img.width
            var x = sx
            while (x < ex) {
                val c = img.gray[rowOff + x]
                val right = img.gray[rowOff + x + 1]
                val down = img.gray[rowOff + img.width + x]
                lumaSum += c
                diffSum += abs(c - right) + abs(c - down)
                count++
                x += step
            }
            y += step
        }
        if (count == 0L) return 180f to 0f
        return (lumaSum.toFloat() / count.toFloat()) to (diffSum.toFloat() / (count * 2f))
    }

    /**
     * Full structured OMR pipeline:
     * 1) Decode QR code (raw + 0/90/180/270 + post-homography rectified QR crop fallback)
     * 2) Detect 4 concentric corner fiducial markers (dual-pass adaptive threshold + rotation-invariant radial check)
     * 3) Solve 4-point perspective homography
     * 4) Sample each bubble interior vs outer white paper ring
     * 5) Classify solid / light / multiple / erased / blank & render rectified overlay preview
     */
    fun processSheetBitmap(
        sourceBitmap: Bitmap,
        knownExam: ExamEntity?,
        examLookup: ((Long) -> ExamEntity?)?,
        sensitivity: ScanSensitivity,
        qrExamResolver: ((SheetCodeGenerator.ParsedQrPayload) -> ExamEntity?)? = null
    ): OmrScanOutput {
        var workingBitmap = sourceBitmap
        var rotatedCreated = false

        var qrOutput = QrCodeCodec.decodeFromBitmap(workingBitmap, requireTopRightQuadrant = false)
        if (qrOutput == null) {
            for (angle in listOf(90f, 180f, 270f)) {
                val rotated = rotateBitmap(sourceBitmap, angle)
                val attempt = QrCodeCodec.decodeFromBitmap(rotated, requireTopRightQuadrant = true)
                if (attempt != null) {
                    workingBitmap = rotated
                    rotatedCreated = true
                    qrOutput = attempt
                    break
                } else {
                    rotated.recycle()
                }
            }
        }

        val grayImg = buildGrayAndBinary(workingBitmap, maxDim = 1800)
        val scaleX = workingBitmap.width.toFloat() / grayImg.width.toFloat()
        val scaleY = workingBitmap.height.toFloat() / grayImg.height.toFloat()

        val rawCorners = findCornerFiducials(grayImg, qrOutput)
        val foundCount = rawCorners.count { it != null }
        if (foundCount < 3) {
            if (rotatedCreated) workingBitmap.recycle()
            return OmrScanOutput(
                success = false,
                qrPayload = qrOutput?.payload,
                alignmentStatus = AlignmentStatus.NOT_FOUND,
                detectedCorners = rawCorners.filterNotNull(),
                rectifiedPreviewBitmap = null,
                detectedAnswers = emptyList(),
                flaggedCount = 0,
                errorMessage = "Could not detect the 4 corner alignment markers ($foundCount/4 found). Fit all 4 corner squares inside the A4 frame on a flat surface."
            )
        }

        var completedCorners = completeFourCorners(rawCorners, grayImg.width, grayImg.height)
        val alignmentStatus = if (foundCount == 4) {
            AlignmentStatus.ALIGNED_4_CORNERS
        } else {
            AlignmentStatus.ESTIMATED_3_CORNERS
        }

        // Fixed canonical fiducials & QR placement across all exams
        val canonicalFiducials = listOf(
            OmrSheetLayout.TOP_LEFT_FIDUCIAL,
            OmrSheetLayout.TOP_RIGHT_FIDUCIAL,
            OmrSheetLayout.BOTTOM_LEFT_FIDUCIAL,
            OmrSheetLayout.BOTTOM_RIGHT_FIDUCIAL
        )

        // Post-corner rectified QR recovery (handles skewed/upside-down sheets without flipping portrait sideways)
        if (qrOutput == null) {
            val tl = completedCorners[0]
            val tr = completedCorners[1]
            val bl = completedCorners[2]
            val br = completedCorners[3]
            val avgW = ((tr.x - tl.x) + (br.x - bl.x)) * 0.5f
            val avgH = ((bl.y - tl.y) + (br.y - tr.y)) * 0.5f
            val cornerOrientations = if (avgW <= avgH) {
                listOf(
                    listOf(tl, tr, bl, br), // 0 deg
                    listOf(br, bl, tr, tl)  // 180 deg
                )
            } else {
                listOf(
                    listOf(tr, br, tl, bl), // 90 deg CCW
                    listOf(bl, tl, br, tr)  // 90 deg CW
                )
            }
            for (orientedCorners in cornerOrientations) {
                val fullResOriented = orientedCorners.map { SheetPoint(it.x * scaleX, it.y * scaleY) }
                val recoveredQr = tryDecodeRectifiedQr(workingBitmap, fullResOriented, canonicalFiducials)
                if (recoveredQr != null) {
                    qrOutput = recoveredQr
                    completedCorners = orientedCorners
                    break
                }
            }
        }

        val resolvedExam = when {
            qrOutput != null && qrExamResolver != null -> qrExamResolver(qrOutput.payload) ?: knownExam
            qrOutput != null && examLookup != null -> examLookup(qrOutput.payload.examId) ?: knownExam
            else -> knownExam
        }

        if (resolvedExam == null) {
            if (rotatedCreated) workingBitmap.recycle()
            return OmrScanOutput(
                success = false,
                qrPayload = qrOutput?.payload,
                alignmentStatus = AlignmentStatus.NOT_FOUND,
                detectedCorners = emptyList(),
                rectifiedPreviewBitmap = null,
                detectedAnswers = emptyList(),
                flaggedCount = 0,
                errorMessage = if (qrOutput == null) {
                    "Could not detect the sheet QR code. Ensure good lighting and align the A4 sheet inside the guide."
                } else {
                    "Examination #${qrOutput.payload.examId} (${qrOutput.payload.sheetCode}) was not found in this device's database."
                }
            )
        }

        val geometry = OmrSheetLayout.computeGeometry(resolvedExam)
        val canonicalPts = listOf(
            geometry.topLeftFiducial,
            geometry.topRightFiducial,
            geometry.bottomLeftFiducial,
            geometry.bottomRightFiducial
        )

        // Homography: canonical A4 -> grayImg coordinates
        val homography = solveHomography(canonicalPts, completedCorners)
        if (homography == null) {
            if (rotatedCreated) workingBitmap.recycle()
            return OmrScanOutput(
                success = false,
                qrPayload = qrOutput?.payload,
                alignmentStatus = AlignmentStatus.NOT_FOUND,
                detectedCorners = completedCorners,
                rectifiedPreviewBitmap = null,
                detectedAnswers = emptyList(),
                flaggedCount = 0,
                errorMessage = "Sheet perspective was too skewed to calibrate. Hold camera parallel above the page."
            )
        }

        // Evaluate every bubble in the canonical geometry
        val detectedAnswers = geometry.itemRows.map { row ->
            val ratios = linkedMapOf<String, Float>()
            for (bubble in row.bubbles) {
                val ratio = sampleBubbleFillRatio(
                    img = grayImg,
                    h = homography,
                    canonX = bubble.centerX,
                    canonY = bubble.centerY,
                    canonRadius = bubble.radius
                )
                ratios[bubble.choiceLabel] = ratio
            }
            classifyItem(row, ratios, sensitivity)
        }

        // Render rectified preview bitmap in workingBitmap resolution and overlay detections
        val fullResCorners = completedCorners.map { SheetPoint(it.x * scaleX, it.y * scaleY) }
        val previewBitmap = renderRectifiedOverlay(
            source = workingBitmap,
            srcCorners = fullResCorners,
            geometry = geometry,
            detectedAnswers = detectedAnswers
        )
        if (rotatedCreated) workingBitmap.recycle()

        val flaggedCount = detectedAnswers.count { it.reviewReason != ReviewReason.NONE }

        return OmrScanOutput(
            success = true,
            qrPayload = qrOutput?.payload,
            alignmentStatus = alignmentStatus,
            detectedCorners = fullResCorners,
            rectifiedPreviewBitmap = previewBitmap,
            detectedAnswers = detectedAnswers,
            flaggedCount = flaggedCount
        )
    }

    private fun tryDecodeRectifiedQr(
        source: Bitmap,
        srcCorners: List<SheetPoint>,
        canonicalFiducials: List<SheetPoint>
    ): QrDecodeOutput? {
        if (srcCorners.size != 4 || canonicalFiducials.size != 4) return null
        val cropSize = 320
        val pad = 16f
        val qrLeft = OmrSheetLayout.QR_LEFT - pad
        val qrTop = OmrSheetLayout.QR_TOP - pad
        val qrSpan = OmrSheetLayout.QR_SIZE + pad * 2f
        val scale = cropSize.toFloat() / qrSpan

        val srcPts = floatArrayOf(
            srcCorners[0].x, srcCorners[0].y,
            srcCorners[1].x, srcCorners[1].y,
            srcCorners[2].x, srcCorners[2].y,
            srcCorners[3].x, srcCorners[3].y
        )
        val dstPts = floatArrayOf(
            (canonicalFiducials[0].x - qrLeft) * scale, (canonicalFiducials[0].y - qrTop) * scale,
            (canonicalFiducials[1].x - qrLeft) * scale, (canonicalFiducials[1].y - qrTop) * scale,
            (canonicalFiducials[2].x - qrLeft) * scale, (canonicalFiducials[2].y - qrTop) * scale,
            (canonicalFiducials[3].x - qrLeft) * scale, (canonicalFiducials[3].y - qrTop) * scale
        )

        val matrix = Matrix()
        if (!matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)) return null

        val crop = Bitmap.createBitmap(cropSize, cropSize, Bitmap.Config.ARGB_8888)
        return try {
            val canvas = Canvas(crop)
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
            QrCodeCodec.decodeSingleCrop(crop)
        } finally {
            crop.recycle()
        }
    }

    private fun classifyItem(
        row: ItemRowSlot,
        ratios: Map<String, Float>,
        sensitivity: ScanSensitivity
    ): DetectedItemAnswer {
        val sorted = ratios.entries.sortedByDescending { it.value }
        val top1 = sorted.getOrNull(0)
        val top2 = sorted.getOrNull(1)
        val rowMin = sorted.lastOrNull()?.value ?: 0f

        if (top1 == null || top1.value < sensitivity.lightThreshold) {
            return DetectedItemAnswer(
                itemNumber = row.itemNumber,
                questionType = row.questionType,
                selectedAnswer = null,
                candidateAnswers = emptyList(),
                fillRatios = ratios,
                reviewReason = ReviewReason.NONE
            )
        }

        // Reject uniformly unshaded rows where printed letters only caused marginal gray variation
        if (top1.value < sensitivity.solidThreshold * 0.90f && (top1.value - rowMin) < 0.10f) {
            return DetectedItemAnswer(
                itemNumber = row.itemNumber,
                questionType = row.questionType,
                selectedAnswer = null,
                candidateAnswers = emptyList(),
                fillRatios = ratios,
                reviewReason = ReviewReason.NONE
            )
        }

        val candidatesAboveLight = sorted
            .filter { it.value >= sensitivity.lightThreshold }
            .map { it.key }

        // Multiple shaded marks
        if (top2 != null && top2.value >= sensitivity.lightThreshold &&
            ((top1.value - top2.value) < sensitivity.ambiguityDelta || top2.value >= sensitivity.solidThreshold * 0.85f)
        ) {
            return DetectedItemAnswer(
                itemNumber = row.itemNumber,
                questionType = row.questionType,
                selectedAnswer = top1.key,
                candidateAnswers = candidatesAboveLight,
                fillRatios = ratios,
                reviewReason = ReviewReason.MULTIPLE_MARKS
            )
        }

        // Lightly shaded
        if (top1.value < sensitivity.solidThreshold) {
            return DetectedItemAnswer(
                itemNumber = row.itemNumber,
                questionType = row.questionType,
                selectedAnswer = top1.key,
                candidateAnswers = candidatesAboveLight,
                fillRatios = ratios,
                reviewReason = ReviewReason.LIGHT_SHADING
            )
        }

        // Erased / smudged second bubble close to threshold
        if (top2 != null && top2.value >= sensitivity.lightThreshold * 0.82f &&
            (top1.value - top2.value) < sensitivity.ambiguityDelta * 1.45f
        ) {
            return DetectedItemAnswer(
                itemNumber = row.itemNumber,
                questionType = row.questionType,
                selectedAnswer = top1.key,
                candidateAnswers = listOf(top1.key, top2.key),
                fillRatios = ratios,
                reviewReason = ReviewReason.UNCLEAR_MARK
            )
        }

        return DetectedItemAnswer(
            itemNumber = row.itemNumber,
            questionType = row.questionType,
            selectedAnswer = top1.key,
            candidateAnswers = listOf(top1.key),
            fillRatios = ratios,
            reviewReason = ReviewReason.NONE
        )
    }

    private fun sampleBubbleFillRatio(
        img: GrayImage,
        h: DoubleArray,
        canonX: Float,
        canonY: Float,
        canonRadius: Float
    ): Float {
        val center = projectPoint(h, canonX.toDouble(), canonY.toDouble())
        val edge = projectPoint(h, (canonX + canonRadius).toDouble(), canonY.toDouble())
        val cx = center.x
        val cy = center.y
        val imgR = hypot(edge.x - cx, edge.y - cy).coerceIn(3f, 55f)

        val outerR = (imgR * 1.55f).roundToInt()
        val innerRMax = imgR * 0.62f
        val ringRMin = imgR * 1.20f
        val ringRMax = imgR * 1.52f

        val minX = (cx - outerR).roundToInt().coerceIn(0, img.width - 1)
        val maxX = (cx + outerR).roundToInt().coerceIn(0, img.width - 1)
        val minY = (cy - outerR).roundToInt().coerceIn(0, img.height - 1)
        val maxY = (cy + outerR).roundToInt().coerceIn(0, img.height - 1)

        // Use top-half bright pixels around bubble perimeter for clean paper reference
        val ringSamples = ArrayList<Int>(48)
        for (y in minY..maxY) {
            val dy = y - cy
            for (x in minX..maxX) {
                val dx = x - cx
                val d = sqrt(dx * dx + dy * dy)
                if (d in ringRMin..ringRMax) {
                    val lum = img.gray[y * img.width + x]
                    if (lum > 105) {
                        ringSamples.add(lum)
                    }
                }
            }
        }
        val paperMean = if (ringSamples.size >= 6) {
            ringSamples.sort()
            val startIdx = ringSamples.size / 2
            var sum = 0L
            for (i in startIdx until ringSamples.size) sum += ringSamples[i]
            sum.toFloat() / (ringSamples.size - startIdx).toFloat()
        } else 210f

        val darkCutoff = paperMean - max(40f, paperMean * 0.28f)
        val cleanPaperCutoff = paperMean - max(24f, paperMean * 0.14f)

        var innerCount = 0
        var shadedCount = 0
        var cleanPaperCount = 0
        var darknessSum = 0f
        for (y in minY..maxY) {
            val dy = y - cy
            for (x in minX..maxX) {
                val dx = x - cx
                val d = sqrt(dx * dx + dy * dy)
                if (d <= innerRMax) {
                    val lum = img.gray[y * img.width + x]
                    innerCount++
                    if (lum < darkCutoff) {
                        shadedCount++
                    }
                    if (lum >= cleanPaperCutoff) {
                        cleanPaperCount++
                    }
                    val normDark = ((paperMean - lum) / max(paperMean, 1f)).coerceIn(0f, 1f)
                    darknessSum += normDark
                }
            }
        }

        if (innerCount == 0) return 0f
        val areaFraction = shadedCount.toFloat() / innerCount.toFloat()
        val meanDarkness = darknessSum / innerCount.toFloat()
        val cleanPaperFraction = cleanPaperCount.toFloat() / innerCount.toFloat()
        val rawScore = (areaFraction * 0.68f + meanDarkness * 0.32f).coerceIn(0f, 1f)

        // Blank bubble guard: >72% clean unshaded paper inside the inner circle means only printed letter exists
        return if (cleanPaperFraction > 0.72f && areaFraction < 0.24f) {
            min(rawScore, 0.14f)
        } else {
            rawScore
        }
    }

    private fun buildGrayAndBinary(source: Bitmap, maxDim: Int): GrayImage {
        val scale = min(1f, maxDim.toFloat() / max(source.width, source.height).toFloat())
        val w = (source.width * scale).roundToInt().coerceAtLeast(16)
        val h = (source.height * scale).roundToInt().coerceAtLeast(16)
        val scaled = if (scale < 0.999f) {
            Bitmap.createScaledBitmap(source, w, h, true)
        } else source

        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== source) scaled.recycle()

        val gray = IntArray(w * h)
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            gray[i] = (r * 77 + g * 150 + b * 29) shr 8
        }

        val iw = w + 1
        val integral = LongArray(iw * (h + 1))
        for (y in 0 until h) {
            var rowSum = 0L
            val gOff = y * w
            val iCurr = (y + 1) * iw
            val iPrev = y * iw
            for (x in 0 until w) {
                rowSum += gray[gOff + x]
                integral[iCurr + x + 1] = integral[iPrev + x + 1] + rowSum
            }
        }

        val radius = (min(w, h) / 18).coerceIn(14, 52)
        val binary = ByteArray(w * h)
        for (y in 0 until h) {
            val y1 = max(0, y - radius)
            val y2 = min(h - 1, y + radius)
            val y1Row = y1 * iw
            val y2Row = (y2 + 1) * iw
            for (x in 0 until w) {
                val x1 = max(0, x - radius)
                val x2 = min(w - 1, x + radius)
                val count = (x2 - x1 + 1) * (y2 - y1 + 1)
                val sum = integral[y2Row + x2 + 1] -
                    integral[y1Row + x2 + 1] -
                    integral[y2Row + x1] +
                    integral[y1Row + x1]
                val localMean = sum.toFloat() / count.toFloat()
                val idx = y * w + x
                binary[idx] = if (gray[idx] < localMean * 0.85f && gray[idx] < 194) 1 else 0
            }
        }

        return GrayImage(w, h, gray, integral, binary)
    }

    /**
     * Secondary adaptive threshold for a specific corner quadrant when primary binarization misses a corner
     * (e.g., dark desk border pulling down large-window localMean, or soft/low-contrast printing).
     */
    private fun binarizeRegionSmallWindow(
        img: GrayImage,
        sx: Int,
        sy: Int,
        ex: Int,
        ey: Int
    ): ByteArray {
        val w = img.width
        val h = img.height
        val iw = w + 1
        val regW = ex - sx
        val regH = ey - sy
        val out = ByteArray(regW * regH)
        val radius = (min(w, h) / 40).coerceIn(6, 18)

        for (y in sy until ey) {
            val y1 = max(0, y - radius)
            val y2 = min(h - 1, y + radius)
            val y1Row = y1 * iw
            val y2Row = (y2 + 1) * iw
            val outOff = (y - sy) * regW
            for (x in sx until ex) {
                val x1 = max(0, x - radius)
                val x2 = min(w - 1, x + radius)
                val count = (x2 - x1 + 1) * (y2 - y1 + 1)
                val sum = img.integral[y2Row + x2 + 1] -
                    img.integral[y1Row + x2 + 1] -
                    img.integral[y2Row + x1] +
                    img.integral[y1Row + x1]
                val localMean = sum.toFloat() / count.toFloat()
                val g = img.gray[y * w + x]
                out[outOff + (x - sx)] = if (g < localMean * 0.91f && g < 210) 1 else 0
            }
        }
        return out
    }

    /**
     * Searches the 4 wider corner quadrants for concentric bullseye fiducial squares:
     * dark outer square -> bright inner ring -> dark center dot.
     * Uses top-K candidates per quadrant + global A4 quadrilateral geometric verification.
     */
    private fun findCornerFiducials(
        img: GrayImage,
        qrHint: QrDecodeOutput? = null
    ): Array<SheetPoint?> {
        val w = img.width
        val h = img.height
        val searchW = (w * 0.42f).roundToInt()
        val searchH = (h * 0.36f).roundToInt()

        val qrExclCenter = qrHint?.let {
            SheetPoint(it.centerXNorm * w, it.centerYNorm * h)
        }
        val qrExclRadius = min(w, h) * 0.11f

        val quadSpecs = listOf(
            intArrayOf(0, 0, searchW, searchH, 0, 0),
            intArrayOf(w - searchW, 0, w, searchH, w, 0),
            intArrayOf(0, h - searchH, searchW, h, 0, h),
            intArrayOf(w - searchW, h - searchH, w, h, w, h)
        )

        val candidatesPerQuad = quadSpecs.mapIndexed { idx, spec ->
            val sx = spec[0].coerceIn(1, w - 2)
            val sy = spec[1].coerceIn(1, h - 2)
            val ex = spec[2].coerceIn(sx + 1, w - 1)
            val ey = spec[3].coerceIn(sy + 1, h - 1)
            val cx = spec[4].toFloat()
            val cy = spec[5].toFloat()

            var cands = findBullseyeCandidatesInRegion(
                img = img,
                regionBinary = null,
                sx = sx, sy = sy, ex = ex, ey = ey,
                cornerX = cx, cornerY = cy,
                qrExclCenter = if (idx == 1) qrExclCenter else null,
                qrExclRadius = qrExclRadius
            )
            if (cands.isEmpty()) {
                val localBin = binarizeRegionSmallWindow(img, sx, sy, ex, ey)
                cands = findBullseyeCandidatesInRegion(
                    img = img,
                    regionBinary = localBin,
                    sx = sx, sy = sy, ex = ex, ey = ey,
                    cornerX = cx, cornerY = cy,
                    qrExclCenter = if (idx == 1) qrExclCenter else null,
                    qrExclRadius = qrExclRadius
                )
            }
            cands
        }

        return selectBestCornerQuad(candidatesPerQuad, w.toFloat(), h.toFloat())
    }

    private fun findBullseyeCandidatesInRegion(
        img: GrayImage,
        regionBinary: ByteArray?,
        sx: Int,
        sy: Int,
        ex: Int,
        ey: Int,
        cornerX: Float,
        cornerY: Float,
        qrExclCenter: SheetPoint?,
        qrExclRadius: Float
    ): List<CornerCandidate> {
        val regW = ex - sx
        val regH = ey - sy
        val visited = BooleanArray(regW * regH)
        val queue = IntArray(regW * regH)

        val minDim = min(img.width, img.height)
        val minSize = max(11, (minDim * 0.013f).roundToInt())
        val maxSize = max(38, (minDim * 0.145f).roundToInt())
        val maxAreaCap = maxSize * maxSize

        val candidates = mutableListOf<CornerCandidate>()

        fun isDark(gx: Int, gy: Int): Boolean {
            return if (regionBinary != null) {
                regionBinary[(gy - sy) * regW + (gx - sx)].toInt() == 1
            } else {
                img.binary[gy * img.width + gx].toInt() == 1
            }
        }

        for (y in sy until ey) {
            for (x in sx until ex) {
                val localIdx = (y - sy) * regW + (x - sx)
                if (visited[localIdx] || !isDark(x, y)) continue

                var head = 0
                var tail = 0
                queue[tail++] = localIdx
                visited[localIdx] = true

                var minX = x
                var maxX = x
                var minY = y
                var maxY = y
                var count = 0
                var sumX = 0L
                var sumY = 0L

                while (head < tail) {
                    val cur = queue[head++]
                    val cx = sx + (cur % regW)
                    val cy = sy + (cur / regW)
                    count++
                    sumX += cx
                    sumY += cy
                    if (cx < minX) minX = cx
                    if (cx > maxX) maxX = cx
                    if (cy < minY) minY = cy
                    if (cy > maxY) maxY = cy

                    for (dy in -1..1) {
                        val ny = cy + dy
                        if (ny !in sy until ey) continue
                        val rowOff = (ny - sy) * regW
                        for (dx in -1..1) {
                            if (dx == 0 && dy == 0) continue
                            val nx = cx + dx
                            if (nx in sx until ex) {
                                val nLocal = rowOff + (nx - sx)
                                if (!visited[nLocal] && isDark(nx, ny)) {
                                    visited[nLocal] = true
                                    if (tail < queue.size) queue[tail++] = nLocal
                                }
                            }
                        }
                    }
                }

                if (count > maxAreaCap) continue
                val bw = maxX - minX + 1
                val bh = maxY - minY + 1
                if (bw !in minSize..maxSize || bh !in minSize..maxSize) continue

                val aspect = bw.toFloat() / bh.toFloat()
                if (aspect !in 0.58f..1.72f) continue

                val area = bw * bh
                val density = count.toFloat() / area.toFloat()
                // Solid fiducial squares have ~0.50..0.85 density; thin hollow bubbles (~0.18..0.30) are rejected
                if (density !in 0.38f..0.89f) continue

                val centroidX = sumX.toFloat() / count.toFloat()
                val centroidY = sumY.toFloat() / count.toFloat()

                if (qrExclCenter != null && hypot(centroidX - qrExclCenter.x, centroidY - qrExclCenter.y) < qrExclRadius) {
                    continue
                }

                val concentricScore = scoreConcentricBullseye(
                    img = img,
                    cx = centroidX,
                    cy = centroidY,
                    bw = bw,
                    bh = bh,
                    pixelCount = count
                )
                if (concentricScore <= 0f) continue

                val distToCorner = hypot(centroidX - cornerX, centroidY - cornerY)
                val maxDiag = hypot(regW.toFloat(), regH.toFloat()).coerceAtLeast(1f)
                val cornerProximity = 1f - (distToCorner / maxDiag)
                val squareness = 1f - abs(1f - aspect).coerceAtMost(1f)

                val totalScore = concentricScore * 1.8f + squareness * 0.8f + cornerProximity * 2.2f
                candidates.add(CornerCandidate(SheetPoint(centroidX, centroidY), totalScore, (bw + bh) * 0.5f))
            }
        }

        return candidates.sortedByDescending { it.score }.take(8)
    }

    /**
     * Rotation-invariant grayscale verification of the concentric bullseye fiducial:
     * solid center dot (<=0.24*hs) -> bright white ring (0.34..0.55*hs) -> dark outer frame (0.74..1.04*hs).
     * Explicitly rejects QR finder patterns (whose center extends to 0.43*hs) and thin printed bubbles.
     */
    private fun scoreConcentricBullseye(
        img: GrayImage,
        cx: Float,
        cy: Float,
        bw: Int,
        bh: Int,
        pixelCount: Int
    ): Float {
        val hsArea = sqrt(pixelCount.toFloat() / 2.6928f)
        val hsBox = min(bw, bh) * 0.48f
        val hs = ((hsArea + hsBox) * 0.5f).coerceAtLeast(5.0f)

        // 1) Solid dark center dot
        val centerR = (hs * 0.15f).roundToInt().coerceIn(0, 4)
        var centerSum = 0
        var centerCount = 0
        val icx = cx.roundToInt()
        val icy = cy.roundToInt()
        for (dy in -centerR..centerR) {
            val py = (icy + dy).coerceIn(0, img.height - 1)
            for (dx in -centerR..centerR) {
                val px = (icx + dx).coerceIn(0, img.width - 1)
                centerSum += img.gray[py * img.width + px]
                centerCount++
            }
        }
        val centerMean = centerSum.toFloat() / centerCount.coerceAtLeast(1).toFloat()

        // 2) Inner bright white ring at r = 0.45 * hs AND r = 0.34 * hs (rejects QR finders which are dark at 0.34*hs)
        val ringR = hs * 0.45f
        val ringGrays = IntArray(16)
        var ringSum = 0
        for (i in 0 until 16) {
            val sx = (cx + ringR * ANGLE_COS[i]).roundToInt().coerceIn(0, img.width - 1)
            val sy = (cy + ringR * ANGLE_SIN[i]).roundToInt().coerceIn(0, img.height - 1)
            val g = img.gray[sy * img.width + sx]
            ringGrays[i] = g
            ringSum += g
        }
        val ringMean = ringSum.toFloat() / 16f
        if (ringMean - centerMean < 20f) return -1f

        val innerWhiteR = hs * 0.34f
        var innerWhiteSum = 0
        for (i in 0 until 16 step 2) {
            val sx = (cx + innerWhiteR * ANGLE_COS[i]).roundToInt().coerceIn(0, img.width - 1)
            val sy = (cy + innerWhiteR * ANGLE_SIN[i]).roundToInt().coerceIn(0, img.height - 1)
            innerWhiteSum += img.gray[sy * img.width + sx]
        }
        val innerWhiteMean = innerWhiteSum.toFloat() / 8f
        if (innerWhiteMean - centerMean < 14f) return -1f

        // 3) Outer dark frame along 16 rays
        val outerRadii = floatArrayOf(hs * 0.74f, hs * 0.88f, hs * 1.04f)
        val outerMinGrays = IntArray(16)
        var outerSum = 0
        for (i in 0 until 16) {
            var minG = 255
            for (r in outerRadii) {
                val sx = (cx + r * ANGLE_COS[i]).roundToInt().coerceIn(0, img.width - 1)
                val sy = (cy + r * ANGLE_SIN[i]).roundToInt().coerceIn(0, img.height - 1)
                val g = img.gray[sy * img.width + sx]
                if (g < minG) minG = g
            }
            outerMinGrays[i] = minG
            outerSum += minG
        }
        val outerDarkMean = outerSum.toFloat() / 16f
        val ringContrast = ringMean - outerDarkMean
        if (ringContrast < 26f) return -1f
        // Center dot must be truly dark ink, comparable to outer frame (rejects faint gray letters inside bubbles)
        if (centerMean - outerDarkMean > 48f) return -1f

        val midThresh = (ringMean + outerDarkMean) * 0.5f
        var ringBrightCount = 0
        var outerDarkCount = 0
        for (i in 0 until 16) {
            if (ringGrays[i] > midThresh) ringBrightCount++
            if (outerMinGrays[i] < midThresh + 6f) outerDarkCount++
        }
        if (ringBrightCount < 12 || outerDarkCount < 13) return -1f

        // 4) Gentle quiet-zone check outside fiducial
        val qDist = hs * 1.48f
        var brightOutside = 0
        var checkedOutside = 0
        val outsideThresh = outerDarkMean + max(18f, ringContrast * 0.35f)
        for (i in 0 until 16 step 2) {
            val qx = (cx + qDist * ANGLE_COS[i]).roundToInt()
            val qy = (cy + qDist * ANGLE_SIN[i]).roundToInt()
            if (qx in 0 until img.width && qy in 0 until img.height) {
                checkedOutside++
                if (img.gray[qy * img.width + qx] >= outsideThresh) brightOutside++
            }
        }
        if (checkedOutside >= 4 && brightOutside < 4) return -1f

        val contrastNorm = (ringContrast / 120f).coerceIn(0f, 1.5f)
        return (ringBrightCount / 16f) + (outerDarkCount / 16f) + contrastNorm
    }

    /**
     * Picks the best upright A4 quadrilateral (with consistent fiducial sizes) or clean 3-corner fallback.
     */
    private fun selectBestCornerQuad(
        quads: List<List<CornerCandidate>>,
        w: Float,
        h: Float
    ): Array<SheetPoint?> {
        val tls = quads[0]
        val trs = quads[1]
        val bls = quads[2]
        val brs = quads[3]

        if (tls.isNotEmpty() && trs.isNotEmpty() && bls.isNotEmpty() && brs.isNotEmpty()) {
            var bestQuadScore = Float.NEGATIVE_INFINITY
            var bestQuad: Array<SheetPoint?>? = null

            for (tl in tls) {
                for (tr in trs) {
                    val topW = tr.point.x - tl.point.x
                    if (topW < w * 0.22f) continue
                    // Enforce upright horizontal top edge (prevents sideways distortion)
                    if (abs(tr.point.y - tl.point.y) > topW * 0.36f) continue
                    for (bl in bls) {
                        val leftH = bl.point.y - tl.point.y
                        if (leftH < h * 0.28f) continue
                        if (abs(bl.point.x - tl.point.x) > leftH * 0.36f) continue
                        for (br in brs) {
                            val botW = br.point.x - bl.point.x
                            val rightH = br.point.y - tr.point.y
                            if (botW < w * 0.22f || rightH < h * 0.28f) continue
                            if (abs(br.point.y - bl.point.y) > botW * 0.36f) continue
                            if (abs(br.point.x - tr.point.x) > rightH * 0.36f) continue

                            val minS = minOf(tl.sizePx, tr.sizePx, bl.sizePx, br.sizePx)
                            val maxS = maxOf(tl.sizePx, tr.sizePx, bl.sizePx, br.sizePx)
                            if (maxS > minS * 2.25f) continue

                            val wRatio = min(topW, botW) / max(topW, botW)
                            val hRatio = min(leftH, rightH) / max(leftH, rightH)
                            if (wRatio < 0.65f || hRatio < 0.65f) continue

                            val avgW = (topW + botW) * 0.5f
                            val avgH = (leftH + rightH) * 0.5f
                            val quadAspect = avgW / avgH
                            if (quadAspect !in 0.42f..1.05f) continue

                            val skewY = abs((tr.point.y - tl.point.y) - (br.point.y - bl.point.y))
                            val skewX = abs((bl.point.x - tl.point.x) - (br.point.x - tr.point.x))
                            if (skewY > avgH * 0.28f || skewX > avgW * 0.28f) continue

                            val aspectBonus = (1f - abs(quadAspect - 0.676f)).coerceAtLeast(0f)
                            val rectBonus = wRatio + hRatio
                            val sizeBonus = minS / maxS.coerceAtLeast(1f)
                            val score = tl.score + tr.score + bl.score + br.score +
                                rectBonus * 1.6f + aspectBonus * 1.5f + sizeBonus * 1.2f

                            if (score > bestQuadScore) {
                                bestQuadScore = score
                                bestQuad = arrayOf(tl.point, tr.point, bl.point, br.point)
                            }
                        }
                    }
                }
            }
            if (bestQuad != null) return bestQuad
        }

        // Validated 3-corner fallback: pick a geometrically sound 3-corner right-angle triangle
        var bestTriScore = Float.NEGATIVE_INFINITY
        var bestTri: Array<SheetPoint?>? = null

        // Case 0: TL, TR, BL (missing BR)
        if (tls.isNotEmpty() && trs.isNotEmpty() && bls.isNotEmpty()) {
            for (tl in tls) {
                for (tr in trs) {
                    val topW = tr.point.x - tl.point.x
                    if (topW < w * 0.22f || abs(tr.point.y - tl.point.y) > topW * 0.36f) continue
                    for (bl in bls) {
                        val leftH = bl.point.y - tl.point.y
                        if (leftH < h * 0.28f || abs(bl.point.x - tl.point.x) > leftH * 0.36f) continue
                        val minS = minOf(tl.sizePx, tr.sizePx, bl.sizePx)
                        val maxS = maxOf(tl.sizePx, tr.sizePx, bl.sizePx)
                        if (maxS > minS * 2.25f) continue
                        val aspect = topW / leftH
                        if (aspect !in 0.42f..1.05f) continue
                        val ux = tr.point.x - tl.point.x
                        val uy = tr.point.y - tl.point.y
                        val vx = bl.point.x - tl.point.x
                        val vy = bl.point.y - tl.point.y
                        val ortho = abs(ux * vx + uy * vy) / (hypot(ux, uy) * hypot(vx, vy)).coerceAtLeast(1f)
                        if (ortho > 0.30f) continue
                        val score = tl.score + tr.score + bl.score + (1f - ortho) * 1.5f - abs(aspect - 0.676f)
                        if (score > bestTriScore) {
                            bestTriScore = score
                            bestTri = arrayOf(tl.point, tr.point, bl.point, null)
                        }
                    }
                }
            }
        }
        // Case 1: TL, TR, BR (missing BL)
        if (tls.isNotEmpty() && trs.isNotEmpty() && brs.isNotEmpty()) {
            for (tl in tls) {
                for (tr in trs) {
                    val topW = tr.point.x - tl.point.x
                    if (topW < w * 0.22f || abs(tr.point.y - tl.point.y) > topW * 0.36f) continue
                    for (br in brs) {
                        val rightH = br.point.y - tr.point.y
                        if (rightH < h * 0.28f || abs(br.point.x - tr.point.x) > rightH * 0.36f) continue
                        val minS = minOf(tl.sizePx, tr.sizePx, br.sizePx)
                        val maxS = maxOf(tl.sizePx, tr.sizePx, br.sizePx)
                        if (maxS > minS * 2.25f) continue
                        val aspect = topW / rightH
                        if (aspect !in 0.42f..1.05f) continue
                        val ux = tl.point.x - tr.point.x
                        val uy = tl.point.y - tr.point.y
                        val vx = br.point.x - tr.point.x
                        val vy = br.point.y - tr.point.y
                        val ortho = abs(ux * vx + uy * vy) / (hypot(ux, uy) * hypot(vx, vy)).coerceAtLeast(1f)
                        if (ortho > 0.30f) continue
                        val score = tl.score + tr.score + br.score + (1f - ortho) * 1.5f - abs(aspect - 0.676f)
                        if (score > bestTriScore) {
                            bestTriScore = score
                            bestTri = arrayOf(tl.point, tr.point, null, br.point)
                        }
                    }
                }
            }
        }
        // Case 2: TL, BL, BR (missing TR)
        if (tls.isNotEmpty() && bls.isNotEmpty() && brs.isNotEmpty()) {
            for (tl in tls) {
                for (bl in bls) {
                    val leftH = bl.point.y - tl.point.y
                    if (leftH < h * 0.28f || abs(bl.point.x - tl.point.x) > leftH * 0.36f) continue
                    for (br in brs) {
                        val botW = br.point.x - bl.point.x
                        if (botW < w * 0.22f || abs(br.point.y - bl.point.y) > botW * 0.36f) continue
                        val minS = minOf(tl.sizePx, bl.sizePx, br.sizePx)
                        val maxS = maxOf(tl.sizePx, bl.sizePx, br.sizePx)
                        if (maxS > minS * 2.25f) continue
                        val aspect = botW / leftH
                        if (aspect !in 0.42f..1.05f) continue
                        val ux = tl.point.x - bl.point.x
                        val uy = tl.point.y - bl.point.y
                        val vx = br.point.x - bl.point.x
                        val vy = br.point.y - bl.point.y
                        val ortho = abs(ux * vx + uy * vy) / (hypot(ux, uy) * hypot(vx, vy)).coerceAtLeast(1f)
                        if (ortho > 0.30f) continue
                        val score = tl.score + bl.score + br.score + (1f - ortho) * 1.5f - abs(aspect - 0.676f)
                        if (score > bestTriScore) {
                            bestTriScore = score
                            bestTri = arrayOf(tl.point, null, bl.point, br.point)
                        }
                    }
                }
            }
        }
        // Case 3: TR, BL, BR (missing TL)
        if (trs.isNotEmpty() && bls.isNotEmpty() && brs.isNotEmpty()) {
            for (tr in trs) {
                for (br in brs) {
                    val rightH = br.point.y - tr.point.y
                    if (rightH < h * 0.28f || abs(br.point.x - tr.point.x) > rightH * 0.36f) continue
                    for (bl in bls) {
                        val botW = br.point.x - bl.point.x
                        if (botW < w * 0.22f || abs(br.point.y - bl.point.y) > botW * 0.36f) continue
                        val minS = minOf(tr.sizePx, bl.sizePx, br.sizePx)
                        val maxS = maxOf(tr.sizePx, bl.sizePx, br.sizePx)
                        if (maxS > minS * 2.25f) continue
                        val aspect = botW / rightH
                        if (aspect !in 0.42f..1.05f) continue
                        val ux = tr.point.x - br.point.x
                        val uy = tr.point.y - br.point.y
                        val vx = bl.point.x - br.point.x
                        val vy = bl.point.y - br.point.y
                        val ortho = abs(ux * vx + uy * vy) / (hypot(ux, uy) * hypot(vx, vy)).coerceAtLeast(1f)
                        if (ortho > 0.30f) continue
                        val score = tr.score + bl.score + br.score + (1f - ortho) * 1.5f - abs(aspect - 0.676f)
                        if (score > bestTriScore) {
                            bestTriScore = score
                            bestTri = arrayOf(null, tr.point, bl.point, br.point)
                        }
                    }
                }
            }
        }

        return bestTri ?: arrayOfNulls(4)
    }

    private fun completeFourCorners(
        raw: Array<SheetPoint?>,
        w: Int,
        h: Int
    ): List<SheetPoint> {
        val tl = raw[0]
        val tr = raw[1]
        val bl = raw[2]
        val br = raw[3]

        val resolvedTl = tl ?: SheetPoint(
            (tr!!.x - (br!!.x - bl!!.x)).coerceIn(0f, w.toFloat()),
            (bl.y - (br.y - tr.y)).coerceIn(0f, h.toFloat())
        )
        val resolvedTr = tr ?: SheetPoint(
            (resolvedTl.x + (br!!.x - bl!!.x)).coerceIn(0f, w.toFloat()),
            (br.y - (bl.y - resolvedTl.y)).coerceIn(0f, h.toFloat())
        )
        val resolvedBl = bl ?: SheetPoint(
            (br!!.x - (resolvedTr.x - resolvedTl.x)).coerceIn(0f, w.toFloat()),
            (resolvedTl.y + (br.y - resolvedTr.y)).coerceIn(0f, h.toFloat())
        )
        val resolvedBr = br ?: SheetPoint(
            (resolvedTr.x + (resolvedBl.x - resolvedTl.x)).coerceIn(0f, w.toFloat()),
            (resolvedBl.y + (resolvedTr.y - resolvedTl.y)).coerceIn(0f, h.toFloat())
        )
        return listOf(resolvedTl, resolvedTr, resolvedBl, resolvedBr)
    }

    private fun solveHomography(src: List<SheetPoint>, dst: List<SheetPoint>): DoubleArray? {
        if (src.size != 4 || dst.size != 4) return null
        val a = Array(8) { DoubleArray(9) }
        for (i in 0 until 4) {
            val sx = src[i].x.toDouble()
            val sy = src[i].y.toDouble()
            val dx = dst[i].x.toDouble()
            val dy = dst[i].y.toDouble()

            val r1 = i * 2
            a[r1][0] = sx; a[r1][1] = sy; a[r1][2] = 1.0
            a[r1][3] = 0.0; a[r1][4] = 0.0; a[r1][5] = 0.0
            a[r1][6] = -dx * sx; a[r1][7] = -dx * sy; a[r1][8] = dx

            val r2 = i * 2 + 1
            a[r2][0] = 0.0; a[r2][1] = 0.0; a[r2][2] = 0.0
            a[r2][3] = sx; a[r2][4] = sy; a[r2][5] = 1.0
            a[r2][6] = -dy * sx; a[r2][7] = -dy * sy; a[r2][8] = dy
        }

        for (col in 0 until 8) {
            var pivot = col
            for (row in col + 1 until 8) {
                if (abs(a[row][col]) > abs(a[pivot][col])) pivot = row
            }
            if (abs(a[pivot][col]) < 1e-9) return null
            val tmp = a[col]; a[col] = a[pivot]; a[pivot] = tmp

            val div = a[col][col]
            for (c in col..8) a[col][c] /= div

            for (row in 0 until 8) {
                if (row != col) {
                    val factor = a[row][col]
                    for (c in col..8) a[row][c] -= factor * a[col][c]
                }
            }
        }

        return doubleArrayOf(
            a[0][8], a[1][8], a[2][8],
            a[3][8], a[4][8], a[5][8],
            a[6][8], a[7][8], 1.0
        )
    }

    private fun projectPoint(h: DoubleArray, x: Double, y: Double): SheetPoint {
        val denom = h[6] * x + h[7] * y + h[8]
        if (abs(denom) < 1e-9) return SheetPoint(0f, 0f)
        val u = (h[0] * x + h[1] * y + h[2]) / denom
        val v = (h[3] * x + h[4] * y + h[5]) / denom
        return SheetPoint(u.toFloat(), v.toFloat())
    }

    private fun renderRectifiedOverlay(
        source: Bitmap,
        srcCorners: List<SheetPoint>,
        geometry: OmrSheetGeometry,
        detectedAnswers: List<DetectedItemAnswer>
    ): Bitmap {
        val scale = 1.25f
        val outW = (geometry.pageWidth * scale).roundToInt()
        val outH = (geometry.pageHeight * scale).roundToInt()
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)

        val srcPts = floatArrayOf(
            srcCorners[0].x, srcCorners[0].y,
            srcCorners[1].x, srcCorners[1].y,
            srcCorners[2].x, srcCorners[2].y,
            srcCorners[3].x, srcCorners[3].y
        )
        val dstPts = floatArrayOf(
            geometry.topLeftFiducial.x * scale, geometry.topLeftFiducial.y * scale,
            geometry.topRightFiducial.x * scale, geometry.topRightFiducial.y * scale,
            geometry.bottomLeftFiducial.x * scale, geometry.bottomLeftFiducial.y * scale,
            geometry.bottomRightFiducial.x * scale, geometry.bottomRightFiducial.y * scale
        )

        val matrix = Matrix()
        matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)
        canvas.drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG))

        val okStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.6f
            color = Color.parseColor("#1B7A4E")
        }
        val warnStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.0f
            color = Color.parseColor("#D97706")
        }
        val warnFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(60, 217, 119, 6)
        }

        val blankRowStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
            color = Color.parseColor("#D97706")
        }
        val blankRowFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(35, 217, 119, 6)
        }

        val byItem = detectedAnswers.associateBy { it.itemNumber }
        for (row in geometry.itemRows) {
            val det = byItem[row.itemNumber] ?: continue
            val isWarn = det.reviewReason != ReviewReason.NONE
            if (det.selectedAnswer == null && row.bubbles.isNotEmpty()) {
                val firstB = row.bubbles.first()
                val lastB = row.bubbles.last()
                val pad = (firstB.radius + 3f) * scale
                val left = firstB.centerX * scale - pad
                val top = firstB.centerY * scale - pad
                val right = lastB.centerX * scale + pad
                val bottom = lastB.centerY * scale + pad
                canvas.drawRoundRect(left, top, right, bottom, 8f, 8f, blankRowFill)
                canvas.drawRoundRect(left, top, right, bottom, 8f, 8f, blankRowStroke)
            }
            for (bubble in row.bubbles) {
                val isSelected = det.selectedAnswer == bubble.choiceLabel ||
                    (isWarn && det.candidateAnswers.contains(bubble.choiceLabel))
                if (isSelected) {
                    val cx = bubble.centerX * scale
                    val cy = bubble.centerY * scale
                    val r = (bubble.radius + 1.8f) * scale
                    if (isWarn) {
                        canvas.drawCircle(cx, cy, r, warnFill)
                        canvas.drawCircle(cx, cy, r, warnStroke)
                    } else {
                        canvas.drawCircle(cx, cy, r, okStroke)
                    }
                }
            }
        }
        return out
    }

    private fun rotateBitmap(src: Bitmap, degrees: Float): Bitmap {
        val m = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    private fun hypot(dx: Float, dy: Float): Float = sqrt(dx * dx + dy * dy)
}
