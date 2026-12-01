package com.example.domain.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.local.ExamEntity
import com.example.data.local.ScanResultEntity
import com.example.data.model.ClassAnalyticsSummary
import com.example.data.model.ExamType
import com.example.data.model.GradeLevel
import com.example.data.model.ItemCheckStatus
import com.example.data.model.ItemComparison
import com.example.domain.scoring.ScoringEngine
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfReportGenerator {

    private const val PAGE_W = 595
    private const val PAGE_H = 842

    fun generateIndividualReportPdf(
        context: Context,
        exam: ExamEntity,
        result: ScanResultEntity,
        comparisons: List<ItemComparison>
    ): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeCode = result.sheetCode.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "Report_${safeCode}.pdf")

        val pdf = PdfDocument()
        val navyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F2D52")
            style = Paint.Style.FILL
        }
        val greenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1B7A4E")
            style = Paint.Style.FILL
        }
        val titleWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 15f
        }
        val subWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DCE7F7")
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textSize = 10f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F2D52")
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 11.5f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475467")
            textSize = 9.5f
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#101828")
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 10f
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }

        val page1 = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create())
        var canvas = page1.canvas
        canvas.drawColor(Color.WHITE)

        // Banner
        canvas.drawRect(0f, 0f, PAGE_W.toFloat(), 74f, navyPaint)
        canvas.drawRect(0f, 74f, PAGE_W.toFloat(), 78f, greenPaint)
        canvas.drawText(exam.schoolName.uppercase(Locale.US), 36f, 34f, titleWhite)
        canvas.drawText("INDIVIDUAL LEARNER EXAMINATION SCORE REPORT", 36f, 54f, subWhite)

        // Learner & Exam Info Card
        val dateStr = SimpleDateFormat("MMMM dd, yyyy", Locale.US).format(Date(exam.examDateMillis))
        val gradeName = GradeLevel.fromCode(exam.gradeLevelCode).displayName
        val examTypeName = ExamType.fromCode(exam.examTypeCode).displayName

        val teacherDisplay = exam.teacherName.ifBlank { "—" }

        canvas.drawRect(36f, 92f, 559f, 232f, borderPaint)
        canvas.drawText("Learner Name:", 48f, 109f, labelPaint)
        canvas.drawText(result.learnerName, 48f, 123f, valPaint)
        canvas.drawText("Grade & Section:", 310f, 109f, labelPaint)
        canvas.drawText(result.gradeSection.ifBlank { gradeName }, 310f, 123f, valPaint)

        canvas.drawText("Subject:", 48f, 143f, labelPaint)
        canvas.drawText(exam.subjectName, 48f, 157f, valPaint)
        canvas.drawText("Examination:", 310f, 143f, labelPaint)
        canvas.drawText("${exam.termLabel} • $examTypeName", 310f, 157f, valPaint)

        canvas.drawText("Teacher:", 48f, 177f, labelPaint)
        canvas.drawText(teacherDisplay, 48f, 191f, valPaint)
        canvas.drawText("Date of Examination:", 310f, 177f, labelPaint)
        canvas.drawText(dateStr, 310f, 191f, valPaint)

        canvas.drawText("Sheet Code:", 48f, 211f, labelPaint)
        canvas.drawText(result.sheetCode, 48f, 225f, valPaint)
        canvas.drawText("Total Items:", 310f, 211f, labelPaint)
        canvas.drawText("${result.totalItems} Items", 310f, 225f, valPaint)

        // Score Summary Strip
        canvas.drawText("SCORE SUMMARY", 36f, 256f, sectionPaint)
        val boxes = listOf(
            Triple("Final Score", "${result.correctCount} / ${result.totalItems}", "#0F2D52"),
            Triple("Percentage", ScoringEngine.formatPercent(result.percentage), "#1B7A4E"),
            Triple("Correct", "${result.correctCount}", "#1B7A4E"),
            Triple("Incorrect", "${result.incorrectCount}", "#C62828"),
            Triple("Unanswered", "${result.unansweredCount}", "#475467")
        )
        val boxW = (559f - 36f - 4 * 8f) / 5f
        boxes.forEachIndexed { idx, (lbl, v, hex) ->
            val bx = 36f + idx * (boxW + 8f)
            canvas.drawRect(bx, 266f, bx + boxW, 318f, borderPaint)
            canvas.drawText(lbl, bx + 8f, 284f, labelPaint)
            val accentVal = Paint(valPaint).apply {
                color = Color.parseColor(hex)
                textSize = 13.5f
            }
            canvas.drawText(v, bx + 8f, 306f, accentVal)
        }

        // Item-by-Item Table (2 columns on page 1, continuing on page 2 if needed)
        canvas.drawText("ITEM-BY-ITEM ANSWER COMPARISON", 36f, 342f, sectionPaint)
        var y = 358f
        val colCount = 2
        val colW = 252f
        val colGap = 19f
        var pageNum = 1
        var currentPage = page1

        val rowsPerPageCol = 24
        val itemsPerPage = rowsPerPageCol * colCount
        comparisons.forEachIndexed { idx, cmp ->
            val pageItemIdx = idx % itemsPerPage
            if (idx > 0 && pageItemIdx == 0) {
                pdf.finishPage(currentPage)
                pageNum++
                currentPage = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
                canvas = currentPage.canvas
                canvas.drawColor(Color.WHITE)
                canvas.drawText("ITEM-BY-ITEM COMPARISON (CONT.)", 36f, 44f, sectionPaint)
                y = 64f
            }
            val startY = if (pageNum == 1) 358f else 64f
            val colIdx = pageItemIdx / rowsPerPageCol
            val rowIdx = pageItemIdx % rowsPerPageCol
            if (rowIdx == 0) {
                val hx = 36f + colIdx * (colW + colGap)
                canvas.drawText("#", hx + 4f, startY, labelPaint)
                canvas.drawText("Learner", hx + 36f, startY, labelPaint)
                canvas.drawText("Key", hx + 105f, startY, labelPaint)
                canvas.drawText("Result", hx + 155f, startY, labelPaint)
                canvas.drawLine(hx, startY + 4f, hx + colW, startY + 4f, borderPaint)
            }
            val ry = startY + 18f + rowIdx * 18f
            val rx = 36f + colIdx * (colW + colGap)
            canvas.drawText("${cmp.itemNumber}", rx + 4f, ry, valPaint)
            canvas.drawText(cmp.learnerAnswer ?: "—", rx + 36f, ry, valPaint)
            canvas.drawText(cmp.correctAnswer ?: "—", rx + 105f, ry, valPaint)
            val statusColor = when (cmp.status) {
                ItemCheckStatus.CORRECT -> "#1B7A4E"
                ItemCheckStatus.INCORRECT -> "#C62828"
                ItemCheckStatus.UNANSWERED -> "#64748B"
                ItemCheckStatus.NEEDS_REVIEW -> "#D97706"
            }
            val statusLabel = when (cmp.status) {
                ItemCheckStatus.CORRECT -> "Correct"
                ItemCheckStatus.INCORRECT -> "Incorrect"
                ItemCheckStatus.UNANSWERED -> "Blank"
                ItemCheckStatus.NEEDS_REVIEW -> "Review"
            }
            val stPaint = Paint(valPaint).apply { color = Color.parseColor(statusColor); textSize = 9f }
            canvas.drawText(statusLabel, rx + 155f, ry, stPaint)
        }

        pdf.finishPage(currentPage)
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
        return file
    }

    fun generateClassReportPdf(
        context: Context,
        exam: ExamEntity,
        results: List<ScanResultEntity>,
        analytics: ClassAnalyticsSummary
    ): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeSubject = exam.subjectCode.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "ClassReport_${safeSubject}_G${exam.gradeLevelCode}_${exam.examTypeCode}.pdf")

        val pdf = PdfDocument()
        val navyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F2D52") }
        val greenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1B7A4E") }
        val titleWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 15f
        }
        val subWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DCE7F7")
            textSize = 10f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F2D52")
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 11.5f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475467")
            textSize = 9f
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#101828")
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 9.5f
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }

        val gradeName = GradeLevel.fromCode(exam.gradeLevelCode).displayName
        val examTypeName = ExamType.fromCode(exam.examTypeCode).displayName
        val dateStr = SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date(exam.examDateMillis))

        var pageNum = 1
        var currentPage = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
        var canvas = currentPage.canvas
        canvas.drawColor(Color.WHITE)

        canvas.drawRect(0f, 0f, PAGE_W.toFloat(), 72f, navyPaint)
        canvas.drawRect(0f, 72f, PAGE_W.toFloat(), 76f, greenPaint)
        canvas.drawText(exam.schoolName.uppercase(Locale.US), 36f, 32f, titleWhite)
        canvas.drawText("CLASS EXAMINATION CONSOLIDATED REPORT", 36f, 52f, subWhite)

        canvas.drawText(
            "${exam.subjectName} • $gradeName • ${exam.termLabel} • $examTypeName • $dateStr",
            36f,
            95f,
            valPaint
        )
        canvas.drawText(
            "Teacher: ${exam.teacherName.ifBlank { "—" }}",
            36f,
            109f,
            labelPaint
        )

        // Summary KPI grid
        val kpis = listOf(
            "Class Average" to ScoringEngine.formatPercent(analytics.classAveragePercent),
            "Highest Score" to "${analytics.highestScore} / ${exam.totalItems}",
            "Lowest Score" to "${analytics.lowestScore} / ${exam.totalItems}",
            "Completed" to "${analytics.completedCount}",
            "Unscanned" to "${analytics.unscannedCount}"
        )
        val kpiW = (559f - 36f - 4 * 8f) / 5f
        kpis.forEachIndexed { i, (k, v) ->
            val x = 36f + i * (kpiW + 8f)
            canvas.drawRect(x, 120f, x + kpiW, 168f, borderPaint)
            canvas.drawText(k, x + 8f, 138f, labelPaint)
            canvas.drawText(v, x + 8f, 156f, valPaint)
        }

        canvas.drawText("LEARNER SCORES", 36f, 194f, sectionPaint)
        var y = 212f

        fun drawTableHeader(c: Canvas, hy: Float) {
            c.drawText("#", 36f, hy, labelPaint)
            c.drawText("Sheet Code", 62f, hy, labelPaint)
            c.drawText("Learner Name", 175f, hy, labelPaint)
            c.drawText("Score", 385f, hy, labelPaint)
            c.drawText("Total", 440f, hy, labelPaint)
            c.drawText("Percentage", 495f, hy, labelPaint)
            c.drawLine(36f, hy + 5f, 559f, hy + 5f, borderPaint)
        }

        drawTableHeader(canvas, y)
        y += 20f

        results.sortedByDescending { it.percentage }.forEachIndexed { idx, res ->
            if (y > 790f) {
                pdf.finishPage(currentPage)
                pageNum++
                currentPage = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
                canvas = currentPage.canvas
                canvas.drawColor(Color.WHITE)
                canvas.drawText("LEARNER SCORES (CONT.)", 36f, 44f, sectionPaint)
                y = 66f
                drawTableHeader(canvas, y)
                y += 20f
            }
            canvas.drawText("${idx + 1}", 36f, y, labelPaint)
            canvas.drawText(res.sheetCode, 62f, y, labelPaint)
            val nameTrunc = if (res.learnerName.length > 32) res.learnerName.take(29) + "..." else res.learnerName
            canvas.drawText(nameTrunc, 175f, y, valPaint)
            canvas.drawText("${res.correctCount}", 385f, y, valPaint)
            canvas.drawText("${res.totalItems}", 440f, y, labelPaint)
            canvas.drawText(ScoringEngine.formatPercent(res.percentage), 495f, y, valPaint)
            canvas.drawLine(36f, y + 6f, 559f, y + 6f, borderPaint)
            y += 20f
        }

        pdf.finishPage(currentPage)
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
        return file
    }
}
