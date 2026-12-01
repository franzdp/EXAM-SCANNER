package com.example.domain.export

import android.content.Context
import android.util.Xml
import com.example.data.local.ExamEntity
import com.example.data.local.LearnerEntity
import com.example.data.local.ScanResultEntity
import com.example.data.model.ClassAnalyticsSummary
import com.example.data.model.ExamType
import com.example.data.model.GradeLevel
import com.example.domain.scoring.ScoringEngine
import com.example.domain.scoring.SheetCodeGenerator
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Pure Kotlin OpenXML (.xlsx) workbook writer and CSV/.xlsx Learner form importer.
 * Produces real .xlsx spreadsheets compatible with Microsoft Excel, Google Sheets, and WPS Office.
 */
object ExcelWorkbookCodec {

    data class ExcelSheetData(
        val name: String,
        val rows: List<List<String>>
    )

    data class ParsedLearnerFormRow(
        val sequenceNumber: Int?,
        val sheetCode: String,
        val learner: LearnerEntity
    )

    /**
     * Generates an editable Excel (.xlsx) form pre-configured with the examination's
     * school, teacher, subject, grade, term, test type, and formatted unique learner numbers/codes
     * so teachers can encode learner names & numbers in Excel and send/upload via Messenger.
     */
    fun generateEditableLearnerFormXlsx(
        context: Context,
        exam: ExamEntity,
        existingLearners: List<LearnerEntity> = emptyList(),
        totalRows: Int = 50
    ): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeTerm = SheetCodeGenerator.resolveTermCode(exam.termLabel)
        val file = File(
            dir,
            "LearnerForm_${exam.subjectCode}_G${exam.gradeLevelCode}_${safeTerm}${exam.examTypeCode}.xlsx"
        )

        val grade = GradeLevel.fromCode(exam.gradeLevelCode)
        val examType = ExamType.fromCode(exam.examTypeCode)
        val sampleCode = SheetCodeGenerator.generateLearnerSheetCode(
            subjectCode = exam.subjectCode,
            gradeLevel = grade,
            termLabel = exam.termLabel,
            examType = examType,
            learnerSequenceNumber = 1
        )
        val codePrefix = sampleCode.substringBeforeLast("_")

        val rows = mutableListOf<List<String>>()
        rows.add(listOf("BAGACAY ELEMENTARY SCHOOL - EDITABLE LEARNER ENCODING FORM", "", "", "", "", ""))
        rows.add(listOf("School Name", exam.schoolName, "Teacher Name", exam.teacherName.ifBlank { "Teacher" }, "", ""))
        rows.add(listOf("Subject", exam.subjectName, "Grade Level", grade.displayName, "Term & Type", "${exam.termLabel} - ${examType.displayName}"))
        rows.add(listOf("Code Format", "${codePrefix}_NNN (Example: $sampleCode)", "Instructions", "Encode Complete Name & Section next to each Unique Number (001, 002...). Upload back into the app.", "", ""))
        rows.add(emptyList())
        rows.add(listOf("Unique Number", "Unique Sheet Code", "Complete Name", "Grade Level", "Section", "Learner ID (Optional)"))

        val matchingLearners = existingLearners.filter { it.gradeLevelCode == exam.gradeLevelCode }
        val finalRowCount = maxOf(totalRows, matchingLearners.size + 10)
        for (i in 1..finalRowCount) {
            val numStr = String.format(Locale.US, "%03d", i)
            val codeStr = SheetCodeGenerator.generateLearnerSheetCode(
                subjectCode = exam.subjectCode,
                gradeLevel = grade,
                termLabel = exam.termLabel,
                examType = examType,
                learnerSequenceNumber = i
            )
            val learner = matchingLearners.getOrNull(i - 1)
            rows.add(
                listOf(
                    numStr,
                    codeStr,
                    learner?.fullName.orEmpty(),
                    learner?.let { GradeLevel.fromCode(it.gradeLevelCode).displayName } ?: grade.displayName,
                    learner?.section ?: exam.section,
                    learner?.learnerNumberId.orEmpty()
                )
            )
        }

        writeXlsxFile(file, listOf(ExcelSheetData("Learner List", rows)))
        return file
    }

    fun exportClassReportXlsx(
        context: Context,
        exam: ExamEntity,
        results: List<ScanResultEntity>,
        analytics: ClassAnalyticsSummary
    ): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeSubject = exam.subjectCode.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val outFile = File(dir, "ClassReport_${safeSubject}_G${exam.gradeLevelCode}_${exam.examTypeCode}.xlsx")

        val gradeName = GradeLevel.fromCode(exam.gradeLevelCode).displayName
        val examTypeName = ExamType.fromCode(exam.examTypeCode).displayName
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(exam.examDateMillis))

        val scoresRows = mutableListOf<List<String>>()
        scoresRows.add(listOf(exam.schoolName, "", "Teacher", exam.teacherName, "", "", ""))
        scoresRows.add(listOf("Subject", exam.subjectName, "Grade", gradeName, "Term", exam.termLabel, examTypeName))
        scoresRows.add(listOf("Date", dateStr, "Total Items", exam.totalItems.toString(), "Class Average", ScoringEngine.formatPercent(analytics.classAveragePercent), ""))
        scoresRows.add(listOf("Highest Score", analytics.highestScore.toString(), "Lowest Score", analytics.lowestScore.toString(), "Completed", analytics.completedCount.toString(), "Unscanned: ${analytics.unscannedCount}"))
        scoresRows.add(emptyList())
        scoresRows.add(listOf("Rank", "Sheet Code", "Learner Name", "Grade & Section", "Correct", "Incorrect", "Unanswered", "Total Items", "Percentage"))

        results.sortedByDescending { it.percentage }.forEachIndexed { idx, r ->
            scoresRows.add(
                listOf(
                    (idx + 1).toString(),
                    r.sheetCode,
                    r.learnerName,
                    r.gradeSection,
                    r.correctCount.toString(),
                    r.incorrectCount.toString(),
                    r.unansweredCount.toString(),
                    r.totalItems.toString(),
                    ScoringEngine.formatPercent(r.percentage)
                )
            )
        }

        val itemRows = mutableListOf<List<String>>()
        itemRows.add(listOf("Item #", "Type", "Answer Key", "Correct Count", "Incorrect Count", "Unanswered", "Correct Rate (%)"))
        analytics.itemStats.forEach { st ->
            itemRows.add(
                listOf(
                    st.itemNumber.toString(),
                    st.questionType.name,
                    st.correctAnswer,
                    st.correctCount.toString(),
                    st.incorrectCount.toString(),
                    st.unansweredCount.toString(),
                    ScoringEngine.formatPercent(st.correctRatePercent)
                )
            )
        }

        writeXlsxFile(
            outFile = outFile,
            sheets = listOf(
                ExcelSheetData("Learner Scores", scoresRows),
                ExcelSheetData("Item Analysis", itemRows)
            )
        )
        return outFile
    }

    fun exportAllRecordsXlsx(
        context: Context,
        exams: List<ExamEntity>,
        allResults: List<ScanResultEntity>
    ): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val outFile = File(dir, "Bagacay_All_Exam_Records_$stamp.xlsx")
        val examById = exams.associateBy { it.id }

        val rows = mutableListOf<List<String>>()
        rows.add(listOf("Exam ID", "School", "Teacher", "Subject", "Grade", "Term", "Exam Type", "Sheet Code", "Learner Name", "Grade & Section", "Correct", "Total", "Percentage", "Scanned At"))
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        allResults.forEach { r ->
            val ex = examById[r.examId]
            rows.add(
                listOf(
                    r.examId.toString(),
                    ex?.schoolName.orEmpty(),
                    ex?.teacherName.orEmpty(),
                    ex?.subjectName.orEmpty(),
                    ex?.let { GradeLevel.fromCode(it.gradeLevelCode).displayName }.orEmpty(),
                    ex?.termLabel.orEmpty(),
                    ex?.examTypeCode.orEmpty(),
                    r.sheetCode,
                    r.learnerName,
                    r.gradeSection,
                    r.correctCount.toString(),
                    r.totalItems.toString(),
                    ScoringEngine.formatPercent(r.percentage),
                    fmt.format(Date(r.scannedAtMillis))
                )
            )
        }
        writeXlsxFile(outFile, listOf(ExcelSheetData("All Examination Records", rows)))
        return outFile
    }

    fun createSampleLearnersCsv(context: Context): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val file = File(dir, "Bagacay_Learners_Template.csv")
        file.writeText(
            "Complete Name,Grade Level,Section,Learner ID\n" +
                "Dela Cruz, Juan M.,Grade 5,Rizal,100123450001\n" +
                "Santos, Maria Clara,5,Rizal,100123450002\n"
        )
        return file
    }

    fun parseLearnersFromStream(inputStream: InputStream, fileNameOrMime: String): List<LearnerEntity> =
        parseLearnerFormEntriesFromStream(inputStream, fileNameOrMime, fallbackGradeCode = "1").map { it.learner }

    fun parseLearnerFormEntriesFromStream(
        inputStream: InputStream,
        fileNameOrMime: String,
        fallbackGradeCode: String
    ): List<ParsedLearnerFormRow> {
        val lower = fileNameOrMime.lowercase(Locale.US)
        val rawRows = if (lower.endsWith(".xlsx") || lower.contains("spreadsheetml")) {
            readXlsxRows(inputStream)
        } else {
            readCsvRows(inputStream)
        }
        return mapRowsToLearnerFormEntries(rawRows, fallbackGradeCode)
    }

    private fun readCsvRows(inputStream: InputStream): List<List<String>> {
        val lines = BufferedReader(InputStreamReader(inputStream)).readLines()
            .filter { it.isNotBlank() }
        return lines.map { parseCsvLine(it) }
    }

    private fun readXlsxRows(inputStream: InputStream): List<List<String>> {
        val sharedStrings = mutableListOf<String>()
        var sheetXmlBytes: ByteArray? = null

        ZipInputStream(inputStream).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                when {
                    entry.name == "xl/sharedStrings.xml" -> {
                        sharedStrings.addAll(parseSharedStringsXml(zis.readBytes()))
                    }
                    entry.name == "xl/worksheets/sheet1.xml" && sheetXmlBytes == null -> {
                        sheetXmlBytes = zis.readBytes()
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        val bytes = sheetXmlBytes ?: return emptyList()
        return parseWorksheetXml(bytes, sharedStrings)
    }

    private fun mapRowsToLearnerFormEntries(
        rows: List<List<String>>,
        fallbackGradeCode: String
    ): List<ParsedLearnerFormRow> {
        if (rows.isEmpty()) return emptyList()

        // Find the column header row (match individual column titles so instruction banners at the top are skipped)
        val headerRowIdx = rows.indexOfFirst { cols ->
            val lowerCells = cols.map { it.trim().lowercase(Locale.US) }
            val hasNameHeader = lowerCells.any {
                it == "complete name" || it == "learner name" || it == "full name" || it == "name"
            }
            val hasSecondaryHeader = lowerCells.any {
                it == "unique number" || it == "unique sheet code" || it == "sheet code" ||
                    it == "grade level" || it == "grade" || it == "section"
            }
            hasNameHeader && hasSecondaryHeader
        }

        val header = if (headerRowIdx >= 0) {
            rows[headerRowIdx].map { it.trim().lowercase(Locale.US) }
        } else {
            emptyList()
        }
        val dataRows = if (headerRowIdx >= 0) rows.drop(headerRowIdx + 1) else rows

        val seqIdx = header.indexOfFirst { it == "unique number" || it == "no" || it == "#" || it == "number" }
        val codeIdx = header.indexOfFirst { it.contains("sheet code") || it.contains("unique sheet") || it == "code" }
        val nameIdx = header.indexOfFirst { it == "complete name" || it == "learner name" || it == "full name" || it == "name" }
            .takeIf { it >= 0 } ?: if (seqIdx >= 0 || codeIdx >= 0) 2 else 0
        val gradeIdx = header.indexOfFirst { it.contains("grade") }
            .takeIf { it >= 0 } ?: if (seqIdx >= 0 || codeIdx >= 0) 3 else 1
        val sectionIdx = header.indexOfFirst { it.contains("section") }
            .takeIf { it >= 0 } ?: if (seqIdx >= 0 || codeIdx >= 0) 4 else 2
        val idIdx = header.indexOfFirst { it.contains("learner id") || it.contains("lrn") || it == "id" }
            .takeIf { it >= 0 } ?: if (seqIdx >= 0 || codeIdx >= 0) 5 else 3

        return dataRows.mapNotNull { cols ->
            val name = cols.getOrNull(nameIdx)?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null

            val rawSeq = if (seqIdx >= 0) cols.getOrNull(seqIdx)?.trim().orEmpty() else ""
            val rawCode = if (codeIdx >= 0) cols.getOrNull(codeIdx)?.trim().orEmpty() else ""
            val parsedSeq = parseSequenceNumber(rawSeq) ?: parseSequenceFromCode(rawCode)

            val gradeRaw = cols.getOrNull(gradeIdx)?.trim().orEmpty()
            val gradeLevel = if (gradeRaw.isBlank()) {
                GradeLevel.fromCode(fallbackGradeCode)
            } else {
                GradeLevel.fromInput(gradeRaw)
            }
            val section = cols.getOrNull(sectionIdx)?.trim().orEmpty()
            val lrn = cols.getOrNull(idIdx)?.trim().orEmpty()

            ParsedLearnerFormRow(
                sequenceNumber = parsedSeq,
                sheetCode = rawCode,
                learner = LearnerEntity(
                    fullName = name,
                    gradeLevelCode = gradeLevel.code,
                    section = section,
                    learnerNumberId = lrn
                )
            )
        }
    }

    private fun parseSequenceNumber(raw: String): Int? {
        if (raw.isBlank()) return null
        val asDouble = raw.toDoubleOrNull()
        if (asDouble != null && asDouble >= 1.0) return asDouble.toInt()
        return Regex("\\d+").find(raw)?.value?.toIntOrNull()?.takeIf { it >= 1 }
    }

    private fun parseSequenceFromCode(code: String): Int? {
        if (code.isBlank()) return null
        val suffix = code.substringAfterLast("_", "")
        return suffix.toIntOrNull()?.takeIf { it >= 1 }
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    result.add(sb.toString().trim())
                    sb.clear()
                }
                else -> sb.append(c)
            }
            i++
        }
        result.add(sb.toString().trim())
        return result
    }

    private fun parseSharedStringsXml(bytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(bytes.inputStream(), "UTF-8")
        var inSi = false
        var inT = false
        val sb = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "si") {
                        inSi = true
                        sb.clear()
                    } else if (inSi && parser.name == "t") {
                        inT = true
                    }
                }
                XmlPullParser.TEXT -> if (inSi && inT) sb.append(parser.text)
                XmlPullParser.END_TAG -> {
                    if (parser.name == "t") inT = false
                    if (parser.name == "si") {
                        inSi = false
                        list.add(sb.toString())
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseWorksheetXml(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        var currentType: String? = null
        var currentVal = StringBuilder()
        var inVOrT = false
        var currentCellCol = -1

        val parser = Xml.newPullParser()
        parser.setInput(bytes.inputStream(), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> currentRow = mutableListOf()
                        "c" -> {
                            currentType = parser.getAttributeValue(null, "t")
                            val ref = parser.getAttributeValue(null, "r")
                            currentCellCol = parseColIndexFromRef(ref)
                            currentVal.clear()
                        }
                        "v", "t" -> inVOrT = true
                    }
                }
                XmlPullParser.TEXT -> if (inVOrT) currentVal.append(parser.text)
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "v", "t" -> inVOrT = false
                        "c" -> {
                            val raw = currentVal.toString()
                            val resolved = if (currentType == "s") {
                                raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                            } else raw
                            // Pad skipped empty cells so column indices stay aligned even when Excel omits blank cells
                            while (currentCellCol >= 0 && currentRow.size < currentCellCol) {
                                currentRow.add("")
                            }
                            currentRow.add(resolved)
                        }
                        "row" -> if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun parseColIndexFromRef(cellRef: String?): Int {
        if (cellRef.isNullOrBlank()) return -1
        var col = 0
        for (ch in cellRef) {
            if (ch.isLetter()) {
                col = col * 26 + (ch.uppercaseChar() - 'A' + 1)
            } else {
                break
            }
        }
        return col - 1
    }

    private fun writeXlsxFile(outFile: File, sheets: List<ExcelSheetData>) {
        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            fun put(path: String, xml: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(xml.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            val sheetOverrides = sheets.indices.joinToString("\n") { i ->
                """<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
            }
            put(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                |<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                |<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                |<Default Extension="xml" ContentType="application/xml"/>
                |<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                |$sheetOverrides
                |</Types>""".trimMargin()
            )

            put(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                |<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                |<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                |</Relationships>""".trimMargin()
            )

            val sheetTags = sheets.mapIndexed { idx, s ->
                """<sheet name="${escapeXml(s.name.take(31))}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>"""
            }.joinToString("\n")
            put(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                |<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                |<sheets>$sheetTags</sheets>
                |</workbook>""".trimMargin()
            )

            val relTags = sheets.indices.joinToString("\n") { idx ->
                """<Relationship Id="rId${idx + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${idx + 1}.xml"/>"""
            }
            put(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                |<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                |$relTags
                |</Relationships>""".trimMargin()
            )

            sheets.forEachIndexed { idx, sheet ->
                put("xl/worksheets/sheet${idx + 1}.xml", buildWorksheetXml(sheet.rows))
            }
        }
    }

    private fun buildWorksheetXml(rows: List<List<String>>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        rows.forEachIndexed { rIdx, cols ->
            val rNum = rIdx + 1
            sb.append("""<row r="$rNum">""")
            cols.forEachIndexed { cIdx, cellVal ->
                val ref = "${colLetter(cIdx)}$rNum"
                // Preserve leading zeros like "001" as inline string so Excel displays "001" instead of 1
                val isNumeric = cellVal.isNotEmpty() &&
                    cellVal.toDoubleOrNull() != null &&
                    (!cellVal.startsWith("0") || cellVal == "0" || cellVal.startsWith("0."))
                if (isNumeric) {
                    sb.append("""<c r="$ref"><v>$cellVal</v></c>""")
                } else {
                    sb.append("""<c r="$ref" t="inlineStr"><is><t>${escapeXml(cellVal)}</t></is></c>""")
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun colLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A' + (n % 26)))
            n = (n / 26) - 1
        }
        return sb.toString()
    }

    private fun escapeXml(s: String): String =
        s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
}
