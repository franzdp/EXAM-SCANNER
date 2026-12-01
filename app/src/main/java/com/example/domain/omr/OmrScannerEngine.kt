package com.example.domain.omr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import com.example.data.local.ExamEntity
import com.example.data.model.DetectedItemAnswer
import com.example.data.model.ReviewReason
import com.example.data.model.ScanSensitivity
import com.example.domain.scoring.SheetCodeGenerator
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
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
    val guidanceMessage: String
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

    private data class GrayImage(
        val width: Int,
        val height: Int,
        val gray: IntArray,
        val binary: ByteArray // 1 = dark, 0 = light
    )

    fun inspectLiveFrame(bitmap: Bitmap): LiveFramePreviewStatus {
        val qr = QrCodeCodec.decodeFromBitmap(bitmap)
        val grayImg = buildGrayAndBinary(bitmap, maxDim = 800)
        val corners = findCornerFiducials(grayImg)
        val foundCount = corners.count { it != null }
        val status = when {
            foundCount == 4 -> AlignmentStatus.ALIGNED_4_CORNERS
            foundCount == 3 -> AlignmentStatus.ESTIMATED_3_CORNERS
            else -> AlignmentStatus.NOT_FOUND
        }
        val msg = when {
            foundCount < 3 -> "Align all 4 corner markers inside the guide"
            qr == null -> "Corners aligned — hold steady to read sheet QR code"
            foundCount == 3 -> "QR locked (${qr.payload.sheetCode}) — bring 4th corner into view"
            else -> "Ready! Sheet ${qr.payload.sheetCode} locked"
        }
        return LiveFramePreviewStatus(
            qrPayload = qr?.payload,
            cornersFoundCount = foundCount,
            alignmentStatus = status,
            guidanceMessage = msg
        )
    }

    /**
     * Full structured OMR pipeline:
     * 1) Decode QR code (with 0/90/180/270 orientation recovery)
     * 2) Detect 4 concentric corner fiducial markers
     * 3) Solve 4-point perspective homography
     * 4) Sample each bubble interior vs outer white paper ring
     * 5) Classify solid / light / multiple / erased / blank & render rectified overlay preview
     */
    fun processSheetBitmap(
        sourceBitmap: Bitmap,
        knownExam: ExamEntity?,
        examLookup: ((Long) -> ExamEntity?)?,
        sensitivity: ScanSensitivity
    ): OmrScanOutput {
        // Attempt QR decode across orientations if needed
        var workingBitmap = sourceBitmap
        var qrOutput = QrCodeCodec.decodeFromBitmap(workingBitmap, requireTopRightQuadrant = false)
        if (qrOutput == null) {
            for (angle in listOf(90f, 180f, 270f)) {
                val rotated = rotateBitmap(sourceBitmap, angle)
                val attempt = QrCodeCodec.decodeFromBitmap(rotated, requireTopRightQuadrant = true)
                if (attempt != null) {
                    workingBitmap = rotated
                    qrOutput = attempt
                    break
                } else {
                    rotated.recycle()
                }
            }
        }

        val resolvedExam = when {
            qrOutput != null && examLookup != null -> examLookup(qrOutput.payload.examId) ?: knownExam
            else -> knownExam
        }

        if (resolvedExam == null) {
            return OmrScanOutput(
                success = false,
                qrPayload = qrOutput?.payload,
                alignmentStatus = AlignmentStatus.NOT_FOUND,
                detectedCorners = emptyList(),
                rectifiedPreviewBitmap = null,
                detectedAnswers = emptyList(),
                flaggedCount = 0,
                errorMessage = if (qrOutput == null) {
                    "Could not detect the sheet QR code. Ensure good lighting and frame the entire A4 sheet."
                } else {
                    "Examination #${qrOutput.payload.examId} was not found in this device's database."
                }
            )
        }

        val grayImg = buildGrayAndBinary(workingBitmap, maxDim = 1400)
        val scaleX = workingBitmap.width.toFloat() / grayImg.width.toFloat()
        val scaleY = workingBitmap.height.toFloat() / grayImg.height.toFloat()

        val rawCorners = findCornerFiducials(grayImg)
        val foundCount = rawCorners.count { it != null }
        if (foundCount < 3) {
            return OmrScanOutput(
                success = false,
                qrPayload = qrOutput?.payload,
                alignmentStatus = AlignmentStatus.NOT_FOUND,
                detectedCorners = rawCorners.filterNotNull(),
                rectifiedPreviewBitmap = null,
                detectedAnswers = emptyList(),
                flaggedCount = 0,
                errorMessage = "Could not detect the 4 corner alignment markers ($foundCount/4 found). Keep the whole printed border inside the camera frame on a contrasting surface."
            )
        }

        val completedCorners = completeFourCorners(rawCorners, grayImg.width, grayImg.height)
        val alignmentStatus = if (foundCount == 4) {
            AlignmentStatus.ALIGNED_4_CORNERS
        } else {
            AlignmentStatus.ESTIMATED_3_CORNERS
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
            ?: return OmrScanOutput(
                success = false,
                qrPayload = qrOutput?.payload,
                alignmentStatus = AlignmentStatus.NOT_FOUND,
                detectedCorners = completedCorners,
                rectifiedPreviewBitmap = null,
                detectedAnswers = emptyList(),
                flaggedCount = 0,
                errorMessage = "Sheet perspective was too skewed to calibrate. Hold camera parallel above the page."
            )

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

    private fun classifyItem(
        row: ItemRowSlot,
        ratios: Map<String, Float>,
        sensitivity: ScanSensitivity
    ): DetectedItemAnswer {
        val sorted = ratios.entries.sortedByDescending { it.value }
        val top1 = sorted.getOrNull(0)
        val top2 = sorted.getOrNull(1)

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
        val imgR = hypot(edge.x - cx, edge.y - cy).coerceIn(3f, 45f)

        val outerR = (imgR * 1.65f).roundToInt()
        val innerRMax = imgR * 0.62f
        val ringRMin = imgR * 1.25f
        val ringRMax = imgR * 1.65f

        val minX = (cx - outerR).roundToInt().coerceIn(0, img.width - 1)
        val maxX = (cx + outerR).roundToInt().coerceIn(0, img.width - 1)
        val minY = (cy - outerR).roundToInt().coerceIn(0, img.height - 1)
        val maxY = (cy + outerR).roundToInt().coerceIn(0, img.height - 1)

        var ringSum = 0L
        var ringCount = 0
        for (y in minY..maxY) {
            val dy = y - cy
            for (x in minX..maxX) {
                val dx = x - cx
                val d = sqrt(dx * dx + dy * dy)
                if (d in ringRMin..ringRMax) {
                    val lum = img.gray[y * img.width + x]
                    // Ignore printed letters/adjacent strokes by weighting lighter paper pixels
                    if (lum > 110) {
                        ringSum += lum
                        ringCount++
                    }
                }
            }
        }
        val paperMean = if (ringCount > 4) ringSum.toFloat() / ringCount.toFloat() else 210f
        val darkCutoff = paperMean - max(32f, paperMean * 0.25f)

        var innerCount = 0
        var shadedCount = 0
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
                    val normDark = ((paperMean - lum) / max(paperMean, 1f)).coerceIn(0f, 1f)
                    darknessSum += normDark
                }
            }
        }

        if (innerCount == 0) return 0f
        val areaFraction = shadedCount.toFloat() / innerCount.toFloat()
        val meanDarkness = darknessSum / innerCount.toFloat()
        return (areaFraction * 0.72f + meanDarkness * 0.45f).coerceIn(0f, 1f)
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

        // Integral image for fast adaptive local thresholding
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

        val radius = (min(w, h) / 26).coerceIn(10, 38)
        val binary = ByteArray(w * h)
        for (y in 0 until h) {
            val y1 = max(0, y - radius)
            val y2 = min(h - 1, y + radius)
            for (x in 0 until w) {
                val x1 = max(0, x - radius)
                val x2 = min(w - 1, x + radius)
                val count = (x2 - x1 + 1) * (y2 - y1 + 1)
                val sum = integral[(y2 + 1) * iw + (x2 + 1)] -
                    integral[y1 * iw + (x2 + 1)] -
                    integral[(y2 + 1) * iw + x1] +
                    integral[y1 * iw + x1]
                val localMean = sum.toFloat() / count.toFloat()
                val idx = y * w + x
                binary[idx] = if (gray[idx] < localMean * 0.82f && gray[idx] < 185) 1 else 0
            }
        }

        return GrayImage(w, h, gray, binary)
    }

    /**
     * Searches the 4 corner regions for concentric bullseye fiducial squares:
     * dark outer square -> bright inner ring -> dark center dot.
     */
    private fun findCornerFiducials(img: GrayImage): Array<SheetPoint?> {
        val w = img.width
        val h = img.height
        val searchW = (w * 0.30f).roundToInt()
        val searchH = (h * 0.26f).roundToInt()

        val tl = findBullseyeInRegion(img, 0, 0, searchW, searchH, cornerX = 0f, cornerY = 0f)
        val tr = findBullseyeInRegion(img, w - searchW, 0, w, searchH, cornerX = w.toFloat(), cornerY = 0f)
        val bl = findBullseyeInRegion(img, 0, h - searchH, searchW, h, cornerX = 0f, cornerY = h.toFloat())
        val br = findBullseyeInRegion(img, w - searchW, h - searchH, w, h, cornerX = w.toFloat(), cornerY = h.toFloat())
        return arrayOf(tl, tr, bl, br)
    }

    private fun findBullseyeInRegion(
        img: GrayImage,
        startX: Int,
        startY: Int,
        endX: Int,
        endY: Int,
        cornerX: Float,
        cornerY: Float
    ): SheetPoint? {
        val sx = startX.coerceIn(1, img.width - 2)
        val sy = startY.coerceIn(1, img.height - 2)
        val ex = endX.coerceIn(sx + 1, img.width - 1)
        val ey = endY.coerceIn(sy + 1, img.height - 1)

        val regW = ex - sx
        val regH = ey - sy
        val visited = BooleanArray(regW * regH)
        val queue = IntArray(regW * regH)

        val minSize = max(8, (min(img.width, img.height) * 0.013f).roundToInt())
        val maxSize = max(24, (min(img.width, img.height) * 0.095f).roundToInt())

        var bestScore = Float.NEGATIVE_INFINITY
        var bestPoint: SheetPoint? = null

        for (y in sy until ey) {
            for (x in sx until ex) {
                val localIdx = (y - sy) * regW + (x - sx)
                if (visited[localIdx] || img.binary[y * img.width + x].toInt() == 0) continue

                // BFS connected component of dark outer square
                var head = 0
                var tail = 0
                queue[tail++] = localIdx
                visited[localIdx] = true

                var minX = x
                var maxX = x
                var minY = y
                var maxY = y
                var count = 0

                while (head < tail) {
                    val cur = queue[head++]
                    val cx = sx + (cur % regW)
                    val cy = sy + (cur / regW)
                    count++
                    if (cx < minX) minX = cx
                    if (cx > maxX) maxX = cx
                    if (cy < minY) minY = cy
                    if (cy > maxY) maxY = cy

                    val neighbors = intArrayOf(cx - 1, cy, cx + 1, cy, cx, cy - 1, cx, cy + 1)
                    for (n in 0 until 4) {
                        val nx = neighbors[n * 2]
                        val ny = neighbors[n * 2 + 1]
                        if (nx in sx until ex && ny in sy until ey) {
                            val nLocal = (ny - sy) * regW + (nx - sx)
                            if (!visited[nLocal] && img.binary[ny * img.width + nx].toInt() == 1) {
                                visited[nLocal] = true
                                queue[tail++] = nLocal
                            }
                        }
                    }
                }

                val bw = maxX - minX + 1
                val bh = maxY - minY + 1
                if (bw !in minSize..maxSize || bh !in minSize..maxSize) continue

                val aspect = bw.toFloat() / bh.toFloat()
                if (aspect !in 0.65f..1.54f) continue

                val area = bw * bh
                val density = count.toFloat() / area.toFloat()
                // Concentric bullseye has outer frame dark + inner white ring + center dot => ~0.40..0.86 density
                if (density !in 0.32f..0.88f) continue

                val centerX = (minX + maxX) / 2f
                val centerY = (minY + maxY) / 2f
                val whiteScore = verifyConcentricStructure(img, minX, minY, maxX, maxY)
                if (whiteScore <= 0f) continue

                // Ensure clean white quiet zone outside the fiducial (rejects QR finder patterns surrounded by QR modules)
                val qPad = max(3, (bw * 0.22f).roundToInt())
                var quietHits = 0
                var quietTotal = 0
                val qSamples = listOf(
                    minX - qPad to centerY.roundToInt(),
                    maxX + qPad to centerY.roundToInt(),
                    centerX.roundToInt() to minY - qPad,
                    centerX.roundToInt() to maxY + qPad,
                    minX - qPad to minY - qPad,
                    maxX + qPad to minY - qPad,
                    minX - qPad to maxY + qPad,
                    maxX + qPad to maxY + qPad
                )
                for ((qx, qy) in qSamples) {
                    if (qx in 0 until img.width && qy in 0 until img.height) {
                        quietTotal++
                        if (img.binary[qy * img.width + qx].toInt() == 0) quietHits++
                    }
                }
                if (quietTotal > 0 && quietHits.toFloat() / quietTotal.toFloat() < 0.78f) continue

                val distToCorner = hypot(centerX - cornerX, centerY - cornerY)
                val maxDiag = hypot(regW.toFloat(), regH.toFloat()).coerceAtLeast(1f)
                val cornerProximity = 1f - (distToCorner / maxDiag)
                val squareness = 1f - abs(1f - aspect)

                val score = whiteScore * 1.8f + squareness * 1.0f + cornerProximity * 2.5f
                if (score > bestScore) {
                    bestScore = score
                    bestPoint = SheetPoint(centerX, centerY)
                }
            }
        }
        return bestPoint
    }

    private fun verifyConcentricStructure(
        img: GrayImage,
        minX: Int,
        minY: Int,
        maxX: Int,
        maxY: Int
    ): Float {
        val bw = maxX - minX + 1
        val bh = maxY - minY + 1
        val cx = (minX + maxX) / 2
        val cy = (minY + maxY) / 2

        // Sample ring at ~21% width from center (true midpoint of white ring)
        var whiteRingHits = 0
        var whiteRingTotal = 0
        val rx = max(1, (bw * 0.21f).roundToInt())
        val ry = max(1, (bh * 0.21f).roundToInt())
        for (dy in listOf(-ry, 0, ry)) {
            for (dx in listOf(-rx, 0, rx)) {
                if (dx == 0 && dy == 0) continue
                val sx = (cx + dx).coerceIn(0, img.width - 1)
                val sy = (cy + dy).coerceIn(0, img.height - 1)
                whiteRingTotal++
                if (img.binary[sy * img.width + sx].toInt() == 0) whiteRingHits++
            }
        }

        val ringRatio = whiteRingHits.toFloat() / whiteRingTotal.toFloat()
        if (ringRatio < 0.60f) return -1f

        // Check dark perimeter border (~41% width from center)
        var borderHits = 0
        var borderTotal = 0
        val bx = max(1, (bw * 0.41f).roundToInt())
        val by = max(1, (bh * 0.41f).roundToInt())
        for (dy in listOf(-by, 0, by)) {
            for (dx in listOf(-bx, 0, bx)) {
                if (dx == 0 && dy == 0) continue
                val sx = (cx + dx).coerceIn(0, img.width - 1)
                val sy = (cy + dy).coerceIn(0, img.height - 1)
                borderTotal++
                if (img.binary[sy * img.width + sx].toInt() == 1) borderHits++
            }
        }
        val borderRatio = borderHits.toFloat() / borderTotal.toFloat()
        if (borderRatio < 0.60f) return -1f

        // Bonus for center dot
        val centerDark = img.binary[cy.coerceIn(0, img.height - 1) * img.width + cx.coerceIn(0, img.width - 1)].toInt() == 1
        return ringRatio + borderRatio + if (centerDark) 0.5f else 0f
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

        // Gaussian elimination with partial pivoting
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

        // Overlay detected rings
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

        val byItem = detectedAnswers.associateBy { it.itemNumber }
        for (row in geometry.itemRows) {
            val det = byItem[row.itemNumber] ?: continue
            val isWarn = det.reviewReason != ReviewReason.NONE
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
