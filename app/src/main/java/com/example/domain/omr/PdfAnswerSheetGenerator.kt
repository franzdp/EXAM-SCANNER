package com.example.domain.omr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.local.AnswerSheetEntity
import com.example.data.local.ExamEntity
import com.example.data.model.ExamType
import com.example.data.model.GradeLevel
import com.example.data.model.QuestionType
import com.example.domain.scoring.SheetCodeGenerator
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfAnswerSheetGenerator {

    fun generatePdf(
        context: Context,
        exam: ExamEntity,
        sheets: List<AnswerSheetEntity>,
        fileName: String
    ): File {
        val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
        val outFile = File(exportsDir, fileName)

        val pdf = PdfDocument()
        val geometry = OmrSheetLayout.computeGeometry(exam)

        sheets.forEachIndexed { index, sheet ->
            val pageInfo = PdfDocument.PageInfo.Builder(
                geometry.pageWidth.toInt(),
                geometry.pageHeight.toInt(),
                index + 1
            ).create()
            val page = pdf.startPage(pageInfo)
            drawSingleSheetPage(
                canvas = page.canvas,
                exam = exam,
                sheet = sheet,
                geometry = geometry
            )
            pdf.finishPage(page)
        }

        FileOutputStream(outFile).use { fos ->
            pdf.writeTo(fos)
        }
        pdf.close()
        return outFile
    }

    /**
     * Also renders a high-resolution PNG/Bitmap of a single answer sheet page (useful for preview
     * and deterministic OMR self-testing).
     */
    fun renderSheetToBitmap(
        exam: ExamEntity,
        sheet: AnswerSheetEntity,
        scale: Float = 2.0f,
        preShadedAnswers: Map<Int, String> = emptyMap()
    ): Bitmap {
        val geometry = OmrSheetLayout.computeGeometry(exam)
        val w = (geometry.pageWidth * scale).toInt()
        val h = (geometry.pageHeight * scale).toInt()
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.scale(scale, scale)
        drawSingleSheetPage(canvas, exam, sheet, geometry, preShadedAnswers)
        canvas.restore()
        return bitmap
    }

    private fun drawSingleSheetPage(
        canvas: Canvas,
        exam: ExamEntity,
        sheet: AnswerSheetEntity,
        geometry: OmrSheetGeometry,
        preShadedAnswers: Map<Int, String> = emptyMap()
    ) {
        canvas.drawColor(Color.WHITE)

        val blackFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }
        val whiteFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val blackStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 1.0f
        }
        val thinBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 0.75f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 13.5f
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 9.5f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textSize = 8.5f
        }
        val boldValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 8.8f
        }
        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.MONOSPACE
            textSize = 8.5f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        val itemNoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 8.2f
        }
        val bubbleLetterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(132, 132, 132)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textSize = 5.6f
            textAlign = Paint.Align.CENTER
        }

        // 1. Draw 4 Corner Concentric Alignment Fiducial Markers
        listOf(
            geometry.topLeftFiducial,
            geometry.topRightFiducial,
            geometry.bottomLeftFiducial,
            geometry.bottomRightFiducial
        ).forEach { pt ->
            val hs = geometry.fiducialHalfSize
            canvas.drawRect(pt.x - hs, pt.y - hs, pt.x + hs, pt.y + hs, blackFill)
            val innerWhite = hs * 0.62f
            canvas.drawRect(pt.x - innerWhite, pt.y - innerWhite, pt.x + innerWhite, pt.y + innerWhite, whiteFill)
            val centerDot = hs * 0.24f
            canvas.drawRect(pt.x - centerDot, pt.y - centerDot, pt.x + centerDot, pt.y + centerDot, blackFill)
        }

        // 2. School & Examination Header
        val headerLeft = 62f
        val headerRight = 438f
        canvas.drawText(exam.schoolName.uppercase(Locale.US), headerLeft, 44f, titlePaint)
        val sheetHeaderLabel = if (sheet.isAnswerKeySheet) {
            "OFFICIAL ANSWER KEY SHEET (AS_KEY)"
        } else {
            "STANDARDIZED EXAMINATION ANSWER SHEET"
        }
        canvas.drawText(sheetHeaderLabel, headerLeft, 58f, subtitlePaint)

        // Metadata Box (4 crisp rows within y=64..154, keeping SHADING GUIDE at y=160 untouched)
        val boxTop = 64f
        val boxBottom = 154f
        val rowHeight = (boxBottom - boxTop) / 4f // 22.5f per row
        val splitX = 275f
        val compactLabelPaint = Paint(labelPaint).apply { textSize = 7.4f }
        val compactValuePaint = Paint(boldValuePaint).apply { textSize = 8.4f }

        canvas.drawRect(headerLeft, boxTop, headerRight, boxBottom, blackStroke)
        canvas.drawLine(headerLeft, boxTop + rowHeight, headerRight, boxTop + rowHeight, thinBorder)
        canvas.drawLine(headerLeft, boxTop + rowHeight * 2f, headerRight, boxTop + rowHeight * 2f, thinBorder)
        canvas.drawLine(headerLeft, boxTop + rowHeight * 3f, headerRight, boxTop + rowHeight * 3f, thinBorder)
        canvas.drawLine(splitX, boxTop, splitX, boxBottom, thinBorder)

        val gradeLabel = GradeLevel.fromCode(exam.gradeLevelCode).displayName
        val examTypeLabel = ExamType.fromCode(exam.examTypeCode).displayName
        val dateStr = SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date(exam.examDateMillis))
        val teacherDisplay = exam.teacherName.ifBlank { "______________________" }

        // Row 1: Learner Name | Grade & Section
        val r1Top = boxTop
        canvas.drawText("Learner Name:", headerLeft + 6f, r1Top + 8.5f, compactLabelPaint)
        canvas.drawText(
            truncateText(sheet.learnerNameSnapshot, compactValuePaint, 198f),
            headerLeft + 6f,
            r1Top + 19f,
            compactValuePaint
        )
        canvas.drawText("Grade & Section:", splitX + 6f, r1Top + 8.5f, compactLabelPaint)
        canvas.drawText(
            truncateText(sheet.gradeSectionSnapshot.ifBlank { gradeLabel }, compactValuePaint, 152f),
            splitX + 6f,
            r1Top + 19f,
            compactValuePaint
        )

        // Row 2: Subject | Term & Exam Type
        val r2Top = boxTop + rowHeight
        canvas.drawText("Subject:", headerLeft + 6f, r2Top + 8.5f, compactLabelPaint)
        canvas.drawText(
            truncateText(exam.subjectName, compactValuePaint, 198f),
            headerLeft + 6f,
            r2Top + 19f,
            compactValuePaint
        )
        canvas.drawText("Term & Exam Type:", splitX + 6f, r2Top + 8.5f, compactLabelPaint)
        canvas.drawText(
            truncateText("${exam.termLabel} • $examTypeLabel", compactValuePaint, 152f),
            splitX + 6f,
            r2Top + 19f,
            compactValuePaint
        )

        // Row 3: Teacher | Date
        val r3Top = boxTop + rowHeight * 2f
        canvas.drawText("Teacher:", headerLeft + 6f, r3Top + 8.5f, compactLabelPaint)
        canvas.drawText(
            truncateText(teacherDisplay, compactValuePaint, 198f),
            headerLeft + 6f,
            r3Top + 19f,
            compactValuePaint
        )
        canvas.drawText("Date:", splitX + 6f, r3Top + 8.5f, compactLabelPaint)
        canvas.drawText(dateStr, splitX + 6f, r3Top + 19f, compactValuePaint)

        // Row 4: Sheet Code | Total Items
        val r4Top = boxTop + rowHeight * 3f
        canvas.drawText("Sheet Code:", headerLeft + 6f, r4Top + 8.5f, compactLabelPaint)
        canvas.drawText(sheet.sheetCode, headerLeft + 6f, r4Top + 19f, compactValuePaint)
        canvas.drawText("Items / Score:", splitX + 6f, r4Top + 8.5f, compactLabelPaint)
        canvas.drawText("______ / ${exam.totalItems}", splitX + 6f, r4Top + 19f, compactValuePaint)

        // 3. QR Code Box (Top Right) - rendered directly as crisp vector modules
        val qrPayload = SheetCodeGenerator.buildQrPayload(exam.id, sheet.sheetCode)
        val qrMatrix = QrCodeCodec.encodeMatrix(qrPayload)
        val quietMargin = 4f
        canvas.drawRect(
            geometry.qrLeft,
            geometry.qrTop,
            geometry.qrLeft + geometry.qrSize,
            geometry.qrTop + geometry.qrSize,
            whiteFill
        )
        val modW = (geometry.qrSize - quietMargin * 2f) / qrMatrix.width.toFloat()
        val modH = (geometry.qrSize - quietMargin * 2f) / qrMatrix.height.toFloat()
        for (my in 0 until qrMatrix.height) {
            for (mx in 0 until qrMatrix.width) {
                if (qrMatrix.get(mx, my)) {
                    val left = geometry.qrLeft + quietMargin + mx * modW
                    val top = geometry.qrTop + quietMargin + my * modH
                    canvas.drawRect(left, top, left + modW + 0.15f, top + modH + 0.15f, blackFill)
                }
            }
        }
        canvas.drawText(
            sheet.sheetCode,
            geometry.qrLeft + geometry.qrSize / 2f,
            geometry.qrTop + geometry.qrSize + 12f,
            monoPaint
        )
        canvas.drawText(
            "${exam.totalItems} Items",
            geometry.qrLeft + geometry.qrSize / 2f,
            geometry.qrTop + geometry.qrSize + 24f,
            labelPaint.apply { textAlign = Paint.Align.CENTER }
        )
        labelPaint.textAlign = Paint.Align.LEFT

        // 4. Shading Guide Strip
        canvas.drawRect(54f, 160f, 541f, 180f, thinBorder)
        canvas.drawText(
            "SHADING GUIDE: Shade the circle completely with a dark pencil or black/blue pen.   CORRECT:",
            62f,
            173f,
            labelPaint
        )
        canvas.drawCircle(428f, 170f, 5f, blackFill)
        canvas.drawText("AVOID:", 445f, 173f, labelPaint)
        canvas.drawCircle(486f, 170f, 5f, blackStroke)
        canvas.drawLine(482f, 166f, 490f, 174f, blackStroke)
        canvas.drawCircle(505f, 170f, 5f, blackStroke)
        canvas.drawLine(502f, 170f, 505f, 173f, blackStroke)
        canvas.drawLine(505f, 173f, 510f, 166f, blackStroke)

        // 5. Outer Bubble Grid Border & Section Header Labels
        canvas.drawRect(
            OmrSheetLayout.GRID_LEFT - 4f,
            OmrSheetLayout.GRID_TOP - 8f,
            OmrSheetLayout.GRID_RIGHT + 4f,
            OmrSheetLayout.GRID_BOTTOM + 6f,
            thinBorder
        )

        // Draw section header caption
        val sectionCaption = buildString {
            if (exam.mcqCount > 0) append("Items 1–${exam.mcqCount}: Multiple Choice  ")
            if (exam.tfCount > 0) {
                val startTf = exam.mcqCount + 1
                append("Items $startTf–${exam.totalItems}: True (T) / False (F)")
            }
        }
        canvas.drawText(sectionCaption, OmrSheetLayout.GRID_LEFT, OmrSheetLayout.GRID_TOP - 11f, subtitlePaint)

        // 6. Draw all Item Rows & Circular Bubbles
        val bubbleStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 0.85f
        }

        for (row in geometry.itemRows) {
            canvas.drawText("${row.itemNumber}.", row.numberLabelX, row.baselineY, itemNoPaint)
            val preFilled = preShadedAnswers[row.itemNumber]
            for (bubble in row.bubbles) {
                if (preFilled != null && preFilled.equals(bubble.choiceLabel, ignoreCase = true)) {
                    canvas.drawCircle(bubble.centerX, bubble.centerY, bubble.radius, blackFill)
                } else {
                    canvas.drawCircle(bubble.centerX, bubble.centerY, bubble.radius, bubbleStroke)
                    canvas.drawText(
                        bubble.choiceLabel,
                        bubble.centerX,
                        bubble.centerY + bubbleLetterPaint.textSize * 0.36f,
                        bubbleLetterPaint
                    )
                }
            }
        }

        // Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 7.5f
        }
        canvas.drawText(
            "Do not fold, crumple, or mark outside the circles. Keep the 4 corner squares clearly visible.",
            66f,
            805f,
            footerPaint
        )
    }

    private fun truncateText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "...") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "..."
    }
}
