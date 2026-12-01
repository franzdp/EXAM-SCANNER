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

    fun generateClassRecordBookPdf(
        context: Context,
        schoolName: String,
        gradeLevel: GradeLevel,
        sectionName: String,
        learnerRows: List<Triple<String, String, String>>, // (learnerName, scoresSummary, averageAndRemarks)
        examCount: Int,
        scannedCount: Int,
        classAveragePercent: Float
    ): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeSection = sectionName.ifBlank { "AllSections" }.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "ClassRecord_G${gradeLevel.code}_${safeSection}.pdf")

        val pdf = PdfDocument()
        val navyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F2D52") }
        val greenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1B7A4E") }
        val titleWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 14.5f
        }
        val subWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DCE7F7")
            textSize = 10f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F2D52")
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 11f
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

        val classLabel = if (sectionName.isNotBlank()) "${gradeLevel.displayName} • Section $sectionName" else "${gradeLevel.displayName} • All Sections"
        val dateStr = SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date())

        var pageNum = 1
        var currentPage = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
        var canvas = currentPage.canvas
        canvas.drawColor(Color.WHITE)

        canvas.drawRect(0f, 0f, PAGE_W.toFloat(), 72f, navyPaint)
        canvas.drawRect(0f, 72f, PAGE_W.toFloat(), 76f, greenPaint)
        canvas.drawText(schoolName.uppercase(Locale.US), 36f, 32f, titleWhite)
        canvas.drawText("CLASS RECORD BOOK • $classLabel", 36f, 52f, subWhite)

        canvas.drawText(
            "Generated: $dateStr • Learners: ${learnerRows.size} • Exams: $examCount • Scanned: $scannedCount • Class Avg: ${ScoringEngine.formatPercent(classAveragePercent)}",
            36f,
            96f,
            labelPaint
        )

        canvas.drawText("LEARNER CLASS RECORD", 36f, 120f, sectionPaint)
        var y = 138f

        fun drawHeader(c: Canvas, hy: Float) {
            c.drawText("#", 36f, hy, labelPaint)
            c.drawText("Learner Name", 58f, hy, labelPaint)
            c.drawText("Exam Scores", 240f, hy, labelPaint)
            c.drawText("Average / Status", 465f, hy, labelPaint)
            c.drawLine(36f, hy + 5f, 559f, hy + 5f, borderPaint)
        }

        drawHeader(canvas, y)
        y += 20f

        learnerRows.forEachIndexed { idx, (name, scoresText, avgText) ->
            if (y > 790f) {
                pdf.finishPage(currentPage)
                pageNum++
                currentPage = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
                canvas = currentPage.canvas
                canvas.drawColor(Color.WHITE)
                canvas.drawText("CLASS RECORD BOOK (CONT.)", 36f, 44f, sectionPaint)
                y = 66f
                drawHeader(canvas, y)
                y += 20f
            }
            canvas.drawText("${idx + 1}", 36f, y, labelPaint)
            val shortName = if (name.length > 26) name.take(23) + "..." else name
            val shortScores = if (scoresText.length > 36) scoresText.take(33) + "..." else scoresText
            canvas.drawText(shortName, 58f, y, valPaint)
            canvas.drawText(shortScores, 240f, y, labelPaint)
            canvas.drawText(avgText, 465f, y, valPaint)
            canvas.drawLine(36f, y + 6f, 559f, y + 6f, borderPaint)
            y += 20f
        }

        pdf.finishPage(currentPage)
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
        return file
    }

    fun generateItemAnalysisReportPdf(
        context: Context,
        exam: ExamEntity,
        analytics: ClassAnalyticsSummary
    ): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeSubject = exam.subjectCode.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "ItemAnalysis_${safeSubject}_G${exam.gradeLevelCode}_${exam.examTypeCode}.pdf")

        val pdf = PdfDocument()
        val navyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F2D52") }
        val greenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1B7A4E") }
        val titleWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 14.5f
        }
        val subWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DCE7F7")
            textSize = 10f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F2D52")
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 11f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475467")
            textSize = 8.8f
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#101828")
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 9.2f
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }

        val gradeName = GradeLevel.fromCode(exam.gradeLevelCode).displayName
        val secInfo = if (exam.section.isNotBlank()) " • Section ${exam.section}" else ""
        val examTypeName = ExamType.fromCode(exam.examTypeCode).displayName
        val dateStr = SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date(exam.examDateMillis))

        val masteredCount = analytics.itemStats.count {
            it.difficultyLevel == com.example.data.model.ItemDifficultyLevel.MASTERED
        }
        val moderateCount = analytics.itemStats.count {
            it.difficultyLevel == com.example.data.model.ItemDifficultyLevel.MODERATE
        }
        val reteachingCount = analytics.itemStats.count {
            it.difficultyLevel == com.example.data.model.ItemDifficultyLevel.NEEDS_RETEACHING
        }

        var pageNum = 1
        var currentPage = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
        var canvas = currentPage.canvas
        canvas.drawColor(Color.WHITE)

        canvas.drawRect(0f, 0f, PAGE_W.toFloat(), 72f, navyPaint)
        canvas.drawRect(0f, 72f, PAGE_W.toFloat(), 76f, greenPaint)
        canvas.drawText(exam.schoolName.uppercase(Locale.US), 36f, 32f, titleWhite)
        canvas.drawText("PER-EXAM ITEM ANALYSIS REPORT", 36f, 52f, subWhite)

        canvas.drawText(
            "${exam.subjectName} • $gradeName$secInfo • ${exam.termLabel} • $examTypeName • $dateStr",
            36f,
            95f,
            valPaint
        )
        canvas.drawText(
            "Teacher: ${exam.teacherName.ifBlank { "—" }} • Total Items: ${exam.totalItems} • Examinees Scanned: ${analytics.completedCount}",
            36f,
            109f,
            labelPaint
        )

        val kpis = listOf(
            "Examinees" to "${analytics.completedCount}",
            "Class MPS" to ScoringEngine.formatPercent(analytics.classAveragePercent),
            "Mastered (75%+)" to "$masteredCount",
            "Moderate (50–74%)" to "$moderateCount",
            "Reteach (<50%)" to "$reteachingCount"
        )
        val kpiW = (559f - 36f - 4 * 8f) / 5f
        kpis.forEachIndexed { i, (k, v) ->
            val x = 36f + i * (kpiW + 8f)
            canvas.drawRect(x, 120f, x + kpiW, 166f, borderPaint)
            canvas.drawText(k, x + 7f, 137f, labelPaint)
            canvas.drawText(v, x + 7f, 155f, valPaint)
        }

        canvas.drawText("ITEM-BY-ITEM ANALYSIS", 36f, 190f, sectionPaint)
        var y = 208f

        fun drawHeader(c: Canvas, hy: Float) {
            c.drawText("Item", 36f, hy, labelPaint)
            c.drawText("Type", 68f, hy, labelPaint)
            c.drawText("Key", 104f, hy, labelPaint)
            c.drawText("Right", 138f, hy, labelPaint)
            c.drawText("Wrong", 178f, hy, labelPaint)
            c.drawText("Blank", 222f, hy, labelPaint)
            c.drawText("% Correct", 264f, hy, labelPaint)
            c.drawText("Common Wrong", 328f, hy, labelPaint)
            c.drawText("Remarks", 435f, hy, labelPaint)
            c.drawLine(36f, hy + 5f, 559f, hy + 5f, borderPaint)
        }

        drawHeader(canvas, y)
        y += 19f

        analytics.itemStats.forEach { stat ->
            if (y > 792f) {
                pdf.finishPage(currentPage)
                pageNum++
                currentPage = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
                canvas = currentPage.canvas
                canvas.drawColor(Color.WHITE)
                canvas.drawText("PER-EXAM ITEM ANALYSIS (CONT.)", 36f, 44f, sectionPaint)
                y = 66f
                drawHeader(canvas, y)
                y += 19f
            }

            val typeLabel = if (stat.questionType == com.example.data.model.QuestionType.MCQ) "MCQ" else "T/F"
            val remarkColor = when (stat.difficultyLevel) {
                com.example.data.model.ItemDifficultyLevel.MASTERED -> "#1B7A4E"
                com.example.data.model.ItemDifficultyLevel.MODERATE -> "#B45309"
                com.example.data.model.ItemDifficultyLevel.NEEDS_RETEACHING -> "#C62828"
                com.example.data.model.ItemDifficultyLevel.NO_DATA -> "#64748B"
            }
            val remarkPaint = Paint(valPaint).apply { color = Color.parseColor(remarkColor); textSize = 8.8f }

            canvas.drawText("#${stat.itemNumber}", 36f, y, valPaint)
            canvas.drawText(typeLabel, 68f, y, labelPaint)
            canvas.drawText(stat.correctAnswer.ifEmpty { "—" }, 104f, y, valPaint)
            canvas.drawText("${stat.correctCount}", 138f, y, valPaint)
            canvas.drawText("${stat.incorrectCount}", 178f, y, labelPaint)
            canvas.drawText("${stat.unansweredCount}", 222f, y, labelPaint)
            canvas.drawText(
                if (stat.totalResponses > 0) ScoringEngine.formatPercent(stat.correctRatePercent) else "—",
                264f,
                y,
                remarkPaint
            )
            canvas.drawText(stat.mostCommonDistractor.ifBlank { "—" }, 328f, y, labelPaint)
            canvas.drawText(stat.remarks, 435f, y, remarkPaint)
            canvas.drawLine(36f, y + 6f, 559f, y + 6f, borderPaint)
            y += 19f
        }

        pdf.finishPage(currentPage)
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
        return file
    }
}
