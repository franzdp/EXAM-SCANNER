package com.example.domain.export

import android.content.Context
import android.util.Xml
import com.example.data.local.AnswerKeyEntity
import com.example.data.local.AnswerSheetEntity
import com.example.data.local.ExamEntity
import com.example.data.local.LearnerEntity
import com.example.data.local.ScanResultEntity
import com.example.data.model.AppSettings
import com.example.data.model.ClassAnalyticsSummary
import com.example.data.model.ClassSectionConfig
import com.example.data.model.ExamType
import com.example.data.model.GradeLevel
import com.example.data.model.SubjectConfig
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

    data class BulkClassImportData(
        val classes: List<ClassSectionConfig>,
        val learners: List<LearnerEntity>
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
        totalRows: Int = 50,
        targetGradeCode: String = exam.gradeLevelCode,
        targetSection: String = exam.section
    ): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeTerm = SheetCodeGenerator.resolveTermCode(exam.termLabel)
        val cleanSection = targetSection.trim()
        val safeSec = if (cleanSection.isNotBlank()) "_${cleanSection.replace(Regex("[^A-Za-z0-9_-]"), "_")}" else ""
        val file = File(
            dir,
            "LearnerForm_${exam.subjectCode}_G${targetGradeCode}${safeSec}_${safeTerm}${exam.examTypeCode}.xlsx"
        )

        val grade = GradeLevel.fromCode(targetGradeCode)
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
        rows.add(listOf("School Name", exam.schoolName, "Teacher Name", exam.teacherName.ifBlank { "Teacher" }, "Section", cleanSection.ifBlank { "All Sections" }))
        rows.add(listOf("Subject", exam.subjectName, "Grade Level", grade.displayName, "Term & Type", "${exam.termLabel} - ${examType.displayName}"))
        rows.add(listOf("Code Format", "${codePrefix}_NNN (Example: $sampleCode)", "Instructions", "Encode Complete Name & Section next to each Unique Number (001, 002...). Upload back into the app.", "", ""))
        rows.add(emptyList())
        rows.add(listOf("Unique Number", "Unique Sheet Code", "Complete Name", "Grade Level", "Section", "Learner ID (Optional)"))

        val matchingLearners = existingLearners.filter { l ->
            l.gradeLevelCode == targetGradeCode &&
                (cleanSection.isBlank() || l.section.equals(cleanSection, ignoreCase = true))
        }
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
                    learner?.section ?: cleanSection,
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

    fun exportItemAnalysisXlsx(
        context: Context,
        exam: ExamEntity,
        analytics: ClassAnalyticsSummary
    ): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeSubject = exam.subjectCode.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val outFile = File(dir, "ItemAnalysis_${safeSubject}_G${exam.gradeLevelCode}_${exam.examTypeCode}.xlsx")

        val gradeName = GradeLevel.fromCode(exam.gradeLevelCode).displayName
        val examTypeName = ExamType.fromCode(exam.examTypeCode).displayName
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(exam.examDateMillis))

        val mastered = analytics.itemStats.count {
            it.difficultyLevel == com.example.data.model.ItemDifficultyLevel.MASTERED
        }
        val moderate = analytics.itemStats.count {
            it.difficultyLevel == com.example.data.model.ItemDifficultyLevel.MODERATE
        }
        val reteaching = analytics.itemStats.count {
            it.difficultyLevel == com.example.data.model.ItemDifficultyLevel.NEEDS_RETEACHING
        }

        val itemRows = mutableListOf<List<String>>()
        itemRows.add(listOf(exam.schoolName.uppercase(Locale.US), "PER-EXAM ITEM ANALYSIS REPORT", "", "", "", "", "", "", "", ""))
        itemRows.add(listOf("Subject", exam.subjectName, "Grade & Section", "$gradeName ${exam.section}".trim(), "Term & Type", "${exam.termLabel} - $examTypeName", "Teacher", exam.teacherName.ifBlank { "—" }, "Date", dateStr))
        itemRows.add(listOf("Total Items", exam.totalItems.toString(), "Examinees", analytics.completedCount.toString(), "Class MPS", ScoringEngine.formatPercent(analytics.classAveragePercent), "Mastered (75%+)", mastered.toString(), "Reteach (<50%)", reteaching.toString()))
        itemRows.add(listOf("Moderate (50-74%)", moderate.toString()))
        itemRows.add(emptyList())
        itemRows.add(
            listOf(
                "Item #",
                "Type",
                "Answer Key",
                "Correct",
                "Incorrect",
                "Unanswered",
                "Total Responses",
                "% Correct",
                "Choice Breakdown",
                "Common Wrong Choice",
                "Remarks"
            )
        )

        analytics.itemStats.forEach { st ->
            val breakdown = st.optionCounts.entries.joinToString(", ") { "${it.key}:${it.value}" }
            itemRows.add(
                listOf(
                    st.itemNumber.toString(),
                    if (st.questionType == com.example.data.model.QuestionType.MCQ) "MCQ" else "T/F",
                    st.correctAnswer.ifEmpty { "—" },
                    st.correctCount.toString(),
                    st.incorrectCount.toString(),
                    st.unansweredCount.toString(),
                    st.totalResponses.toString(),
                    if (st.totalResponses > 0) ScoringEngine.formatPercent(st.correctRatePercent) else "—",
                    breakdown,
                    st.mostCommonDistractor.ifBlank { "—" },
                    st.remarks
                )
            )
        }

        val priorityRows = mutableListOf<List<String>>()
        priorityRows.add(listOf("Priority Items Requiring Review or Reteaching (Sorted Lowest % First)"))
        priorityRows.add(listOf("Item #", "Type", "Key", "% Correct", "Correct / Total", "Common Wrong Choice", "Remarks"))
        analytics.itemStats
            .filter { it.totalResponses > 0 && it.correctRatePercent < 75f }
            .sortedBy { it.correctRatePercent }
            .forEach { st ->
                priorityRows.add(
                    listOf(
                        st.itemNumber.toString(),
                        if (st.questionType == com.example.data.model.QuestionType.MCQ) "MCQ" else "T/F",
                        st.correctAnswer.ifEmpty { "—" },
                        ScoringEngine.formatPercent(st.correctRatePercent),
                        "${st.correctCount}/${st.totalResponses}",
                        st.mostCommonDistractor.ifBlank { "—" },
                        st.remarks
                    )
                )
            }

        writeXlsxFile(
            outFile = outFile,
            sheets = listOf(
                ExcelSheetData("Item Analysis", itemRows),
                ExcelSheetData("Priority Items", priorityRows)
            )
        )
        return outFile
    }

    fun exportAllRecordsXlsx(
        context: Context,
        exams: List<ExamEntity>,
        allResults: List<ScanResultEntity>,
        settings: AppSettings = AppSettings(),
        learners: List<LearnerEntity> = emptyList(),
        answerKeys: List<AnswerKeyEntity> = emptyList(),
        allSheets: List<AnswerSheetEntity> = emptyList()
    ): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val outFile = File(dir, "Bagacay_Complete_Backup_$stamp.xlsx")
        val examById = exams.associateBy { it.id }
        val keyByExamId = answerKeys.associateBy { it.examId }
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

        val allTeachers = (
            listOf(settings.defaultTeacherName.trim()) +
                exams.map { it.teacherName.trim() }
            )
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.US) }
            .sorted()

        val allSections = (
            settings.classSections +
                learners.filter { it.section.isNotBlank() }.map {
                    ClassSectionConfig(it.gradeLevelCode, it.section.trim())
                } +
                exams.filter { it.section.isNotBlank() }.map {
                    ClassSectionConfig(it.gradeLevelCode, it.section.trim())
                }
            )
            .distinctBy { "${it.gradeLevelCode}|${it.sectionName.trim().lowercase(Locale.US)}" }
            .sortedWith(
                compareBy<ClassSectionConfig> { GradeLevel.fromCode(it.gradeLevelCode).sortOrder }
                    .thenBy { it.sectionName.lowercase(Locale.US) }
            )

        val allSubjects = (
            settings.customSubjects +
                exams.filter { it.subjectName.isNotBlank() }.map {
                    SubjectConfig(it.subjectName.trim(), it.subjectCode.trim().uppercase(Locale.US))
                }
            )
            .distinctBy { it.name.trim().lowercase(Locale.US) }

        // 1. School & Summary
        val summaryRows = mutableListOf<List<String>>()
        summaryRows.add(listOf("BAGACAY ELEMENTARY SCHOOL - COMPLETE DATA BACKUP", fmt.format(Date())))
        summaryRows.add(listOf("School Name", settings.schoolName))
        summaryRows.add(listOf("Division / District", settings.schoolDistrict))
        summaryRows.add(listOf("School Head / Principal", settings.schoolHead.ifBlank { "—" }))
        summaryRows.add(listOf("Default Teacher", settings.defaultTeacherName.ifBlank { "—" }))
        summaryRows.add(listOf("Default Grade Level", GradeLevel.fromCode(settings.defaultGradeLevelCode).displayName))
        summaryRows.add(listOf("Default MCQ Choices", settings.defaultMcqChoicesCount.toString()))
        summaryRows.add(listOf("Default Layout", settings.defaultLayoutType.displayName))
        summaryRows.add(listOf("OMR Sensitivity", settings.scanSensitivity.displayName))
        summaryRows.add(listOf("Passing Threshold (%)", settings.passingThresholdPercent.toInt().toString()))
        summaryRows.add(emptyList())
        summaryRows.add(listOf("Total Teachers", allTeachers.size.toString()))
        summaryRows.add(listOf("Total Grade Levels", GradeLevel.entries.size.toString()))
        summaryRows.add(listOf("Total Sections", allSections.size.toString()))
        summaryRows.add(listOf("Total Subjects", allSubjects.size.toString()))
        summaryRows.add(listOf("Total Learners", learners.size.toString()))
        summaryRows.add(listOf("Total Examinations", exams.size.toString()))
        summaryRows.add(listOf("Total Answer Keys", answerKeys.size.toString()))
        summaryRows.add(listOf("Total Scanned Scores", allResults.size.toString()))
        summaryRows.add(listOf("Total Generated Sheets", allSheets.size.toString()))

        // 2. Grade Levels & Sections
        val gradeSectionRows = mutableListOf<List<String>>()
        gradeSectionRows.add(listOf("Grade Code", "Grade Level", "Section", "Learners Count", "Exams Count"))
        allSections.forEach { cfg ->
            val g = GradeLevel.fromCode(cfg.gradeLevelCode)
            val lCount = learners.count {
                it.gradeLevelCode == cfg.gradeLevelCode &&
                    it.section.equals(cfg.sectionName, ignoreCase = true)
            }
            val eCount = exams.count {
                it.gradeLevelCode == cfg.gradeLevelCode &&
                    it.section.equals(cfg.sectionName, ignoreCase = true)
            }
            gradeSectionRows.add(listOf(g.code, g.displayName, cfg.sectionName, lCount.toString(), eCount.toString()))
        }
        if (allSections.isEmpty()) {
            GradeLevel.entries.forEach { g ->
                val lCount = learners.count { it.gradeLevelCode == g.code }
                val eCount = exams.count { it.gradeLevelCode == g.code }
                gradeSectionRows.add(listOf(g.code, g.displayName, "All Sections", lCount.toString(), eCount.toString()))
            }
        }

        // 3. Teachers & Subjects
        val teacherSubjectRows = mutableListOf<List<String>>()
        teacherSubjectRows.add(listOf("Teachers", "Exams Handled"))
        allTeachers.forEach { t ->
            val count = exams.count { it.teacherName.equals(t, ignoreCase = true) }
            teacherSubjectRows.add(listOf(t, count.toString()))
        }
        teacherSubjectRows.add(emptyList())
        teacherSubjectRows.add(listOf("Subject Name", "Subject Code"))
        allSubjects.forEach { s ->
            teacherSubjectRows.add(listOf(s.name, s.code))
        }

        // 4. Learners
        val learnerRows = mutableListOf<List<String>>()
        learnerRows.add(listOf("Learner ID (DB)", "Complete Name", "Grade Level", "Section", "LRN / Learner ID"))
        learners
            .sortedWith(
                compareBy<LearnerEntity> { GradeLevel.fromCode(it.gradeLevelCode).sortOrder }
                    .thenBy { it.section.lowercase(Locale.US) }
                    .thenBy { it.fullName.lowercase(Locale.US) }
            )
            .forEach { l ->
                learnerRows.add(
                    listOf(
                        l.id.toString(),
                        l.fullName,
                        GradeLevel.fromCode(l.gradeLevelCode).displayName,
                        l.section.ifBlank { "—" },
                        l.learnerNumberId
                    )
                )
            }

        // 5. Examinations
        val examRows = mutableListOf<List<String>>()
        examRows.add(listOf("Exam ID", "UUID", "School", "Teacher", "Subject", "Code", "Grade", "Section", "Term", "Type", "MCQ", "Choices", "T/F", "Total Items", "Layout", "Has Key", "Exam Date"))
        exams.forEach { ex ->
            examRows.add(
                listOf(
                    ex.id.toString(),
                    ex.examUuid,
                    ex.schoolName,
                    ex.teacherName,
                    ex.subjectName,
                    ex.subjectCode,
                    GradeLevel.fromCode(ex.gradeLevelCode).displayName,
                    ex.section.ifBlank { "All Sections" },
                    ex.termLabel,
                    ex.examTypeCode,
                    ex.mcqCount.toString(),
                    ex.mcqChoicesCount.toString(),
                    ex.tfCount.toString(),
                    ex.totalItems.toString(),
                    ex.layoutType,
                    if (keyByExamId.containsKey(ex.id)) "Yes" else "No",
                    fmt.format(Date(ex.examDateMillis))
                )
            )
        }

        // 6. Answer Keys
        val keyRows = mutableListOf<List<String>>()
        keyRows.add(listOf("Exam ID", "Subject", "Grade & Section", "Term & Type", "Version", "Source", "Item #", "Correct Answer"))
        answerKeys.forEach { k ->
            val ex = examById[k.examId]
            val keyMap = ScoringEngine.decodeKeyMap(k.answersJson)
            keyMap.toSortedMap().forEach { (itemNum, ans) ->
                keyRows.add(
                    listOf(
                        k.examId.toString(),
                        ex?.subjectName.orEmpty(),
                        ex?.let { "${GradeLevel.fromCode(it.gradeLevelCode).displayName} ${it.section}".trim() }.orEmpty(),
                        ex?.let { "${it.termLabel} ${it.examTypeCode}" }.orEmpty(),
                        k.currentVersion.toString(),
                        k.lastSource,
                        itemNum.toString(),
                        ans
                    )
                )
            }
        }

        // 7. Scores & Scan Results
        val scoreRows = mutableListOf<List<String>>()
        scoreRows.add(listOf("Exam ID", "School", "Teacher", "Subject", "Grade", "Term", "Exam Type", "Sheet Code", "Learner Name", "Grade & Section", "Correct", "Incorrect", "Unanswered", "Needs Review", "Total", "Percentage", "Manually Corrected", "Scanned At"))
        allResults.forEach { r ->
            val ex = examById[r.examId]
            scoreRows.add(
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
                    r.incorrectCount.toString(),
                    r.unansweredCount.toString(),
                    r.needsReviewCount.toString(),
                    r.totalItems.toString(),
                    ScoringEngine.formatPercent(r.percentage),
                    if (r.wasManuallyCorrected) "Yes" else "No",
                    fmt.format(Date(r.scannedAtMillis))
                )
            )
        }

        // 8. Generated Answer Sheets
        val sheetRows = mutableListOf<List<String>>()
        sheetRows.add(listOf("Exam ID", "Subject", "Seq #", "Sheet Code", "Learner Name", "Grade & Section", "Is Answer Key Sheet"))
        allSheets.forEach { sh ->
            val ex = examById[sh.examId]
            sheetRows.add(
                listOf(
                    sh.examId.toString(),
                    ex?.subjectName.orEmpty(),
                    sh.sequenceNumber.toString(),
                    sh.sheetCode,
                    sh.learnerNameSnapshot,
                    sh.gradeSectionSnapshot,
                    if (sh.isAnswerKeySheet) "Yes" else "No"
                )
            )
        }

        writeXlsxFile(
            outFile = outFile,
            sheets = listOf(
                ExcelSheetData("School & Summary", summaryRows),
                ExcelSheetData("Grade & Sections", gradeSectionRows),
                ExcelSheetData("Teachers & Subjects", teacherSubjectRows),
                ExcelSheetData("Learners", learnerRows),
                ExcelSheetData("Examinations", examRows),
                ExcelSheetData("Answer Keys", keyRows),
                ExcelSheetData("Scores & Scan Results", scoreRows),
                ExcelSheetData("Generated Sheets", sheetRows)
            )
        )
        return outFile
    }

    fun exportClassRecordBookXlsx(
        context: Context,
        schoolName: String,
        gradeLevel: GradeLevel,
        sectionName: String,
        learners: List<LearnerEntity>,
        exams: List<ExamEntity>,
        results: List<ScanResultEntity>,
        passingThresholdPercent: Float
    ): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeSection = sectionName.ifBlank { "AllSections" }.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val outFile = File(dir, "ClassRecord_G${gradeLevel.code}_${safeSection}.xlsx")

        val classLabel = if (sectionName.isNotBlank()) "${gradeLevel.displayName} - $sectionName" else "${gradeLevel.displayName} (All Sections)"
        val classAverage = if (results.isNotEmpty()) results.map { it.percentage }.average().toFloat() else 0f

        val matrixRows = mutableListOf<List<String>>()
        matrixRows.add(listOf(schoolName.uppercase(Locale.US), "CLASS RECORD", classLabel))
        matrixRows.add(
            listOf(
                "Total Learners", learners.size.toString(),
                "Examinations", exams.size.toString(),
                "Sheets Scanned", results.size.toString(),
                "Class Average", ScoringEngine.formatPercent(classAverage)
            )
        )
        matrixRows.add(emptyList())

        val header = mutableListOf("No.", "Complete Name", "Section", "Learner ID")
        exams.forEach { ex ->
            header.add("${ex.subjectCode} ${ex.termLabel} ${ex.examTypeCode} (/${ex.totalItems})")
        }
        header.addAll(listOf("Exams Taken", "Average %", "Remarks"))
        matrixRows.add(header)

        val resultByExamAndLearner = ScoringEngine.resolveLearnerScanMap(
            learners = learners,
            exams = exams,
            results = results
        )

        learners.sortedBy { it.fullName.lowercase(Locale.US) }.forEachIndexed { idx, learner ->
            val row = mutableListOf(
                (idx + 1).toString(),
                learner.fullName,
                learner.section.ifBlank { "—" },
                learner.learnerNumberId.ifBlank { "—" }
            )
            val learnerScores = mutableListOf<Float>()
            exams.forEach { ex ->
                val res = resultByExamAndLearner[ex.id to learner.id]
                if (res != null) {
                    row.add("${res.correctCount}/${res.totalItems} (${ScoringEngine.formatPercent(res.percentage)})")
                    learnerScores.add(res.percentage)
                } else {
                    row.add("—")
                }
            }
            val avg = if (learnerScores.isNotEmpty()) learnerScores.average().toFloat() else null
            val remarks = when {
                avg == null -> "Pending"
                avg >= passingThresholdPercent -> "Passed"
                else -> "Needs Support"
            }
            row.add(learnerScores.size.toString())
            row.add(if (avg != null) ScoringEngine.formatPercent(avg) else "—")
            row.add(remarks)
            matrixRows.add(row)
        }

        val scanRows = mutableListOf<List<String>>()
        scanRows.add(listOf("Subject", "Term & Type", "Teacher", "Sheet Code", "Learner Name", "Score", "Total", "Percentage"))
        val examById = exams.associateBy { it.id }
        results.forEach { res ->
            val ex = examById[res.examId]
            scanRows.add(
                listOf(
                    ex?.subjectName.orEmpty(),
                    ex?.let { "${it.termLabel} ${it.examTypeCode}" }.orEmpty(),
                    ex?.teacherName.orEmpty(),
                    res.sheetCode,
                    res.learnerName,
                    res.correctCount.toString(),
                    res.totalItems.toString(),
                    ScoringEngine.formatPercent(res.percentage)
                )
            )
        }

        writeXlsxFile(
            outFile = outFile,
            sheets = listOf(
                ExcelSheetData("Class Record", matrixRows),
                ExcelSheetData("Scanned Scores", scanRows)
            )
        )
        return outFile
    }

    fun buildSampleLearnersCsvContent(): String =
        "\uFEFF" +
            "Complete Name,Grade Level,Section,Learner ID\r\n" +
            "\"Dela Cruz, Juan M.\",Grade 5,Rizal,001\r\n" +
            "\"Santos, Maria Clara\",Grade 5,Rizal,002\r\n" +
            "\"Reyes, Jose P.\",Grade 6,Bonifacio,001\r\n"

    fun createSampleLearnersCsv(context: Context): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val file = File(dir, "Bagacay_Learners_Template.csv")
        file.writeText(buildSampleLearnersCsvContent(), Charsets.UTF_8)
        return file
    }

    fun parseLearnersFromStream(
        inputStream: InputStream,
        fileNameOrMime: String,
        fallbackGradeCode: String = "1",
        fallbackSection: String = ""
    ): List<LearnerEntity> =
        parseLearnerFormEntriesFromStream(
            inputStream = inputStream,
            fileNameOrMime = fileNameOrMime,
            fallbackGradeCode = fallbackGradeCode,
            fallbackSection = fallbackSection
        ).map { it.learner }

    fun parseBulkClassesAndLearnersFromStream(
        inputStream: InputStream,
        fileNameOrMime: String,
        fallbackGradeCode: String = "1",
        fallbackSection: String = ""
    ): BulkClassImportData {
        val lower = fileNameOrMime.lowercase(Locale.US)
        val rawRows = if (lower.endsWith(".xlsx") || lower.contains("spreadsheetml")) {
            readXlsxRows(inputStream)
        } else {
            readCsvRows(inputStream)
        }
        return mapRowsToBulkClassImport(rawRows, fallbackGradeCode, fallbackSection)
    }

    fun parseLearnerFormEntriesFromStream(
        inputStream: InputStream,
        fileNameOrMime: String,
        fallbackGradeCode: String,
        fallbackSection: String = ""
    ): List<ParsedLearnerFormRow> {
        val lower = fileNameOrMime.lowercase(Locale.US)
        val rawRows = if (lower.endsWith(".xlsx") || lower.contains("spreadsheetml")) {
            readXlsxRows(inputStream)
        } else {
            readCsvRows(inputStream)
        }
        return mapRowsToLearnerFormEntries(rawRows, fallbackGradeCode, fallbackSection)
    }

    private fun readCsvRows(inputStream: InputStream): List<List<String>> {
        val lines = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).readLines()
            .mapIndexed { idx, s -> if (idx == 0) s.removePrefix("\uFEFF") else s }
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
        fallbackGradeCode: String,
        fallbackSection: String = ""
    ): List<ParsedLearnerFormRow> {
        if (rows.isEmpty()) return emptyList()

        val nameHeaderTokens = setOf(
            "complete name",
            "learner name",
            "learners name",
            "full name",
            "student name",
            "name",
            "learner",
            "learners"
        )

        // Find the column header row (supports both multi-column forms and simple name-only CSVs; never requires subject)
        val headerRowIdx = rows.indexOfFirst { cols ->
            val lowerCells = cols.map { it.trim().lowercase(Locale.US) }
            val hasNameHeader = lowerCells.any { it in nameHeaderTokens }
            val hasSecondaryHeader = lowerCells.any {
                it == "unique number" || it == "unique sheet code" || it == "sheet code" ||
                    it == "grade level" || it == "grade" || it == "section" ||
                    it == "learner id" || it == "lrn" || it == "id"
            }
            hasNameHeader && (hasSecondaryHeader || cols.count { it.isNotBlank() } <= 2)
        }

        val header = if (headerRowIdx >= 0) {
            rows[headerRowIdx].map { it.trim().lowercase(Locale.US) }
        } else {
            emptyList()
        }
        val dataRows = if (headerRowIdx >= 0) rows.drop(headerRowIdx + 1) else rows

        val seqIdx = header.indexOfFirst { it == "unique number" || it == "no" || it == "#" || it == "number" }
        val codeIdx = header.indexOfFirst { it.contains("sheet code") || it.contains("unique sheet") || it == "code" }
        val nameIdx = header.indexOfFirst { it in nameHeaderTokens }
            .takeIf { it >= 0 } ?: if (seqIdx >= 0 || codeIdx >= 0) 2 else 0
        val gradeIdx = if (headerRowIdx >= 0) {
            header.indexOfFirst { it.contains("grade") }
        } else {
            if (seqIdx >= 0 || codeIdx >= 0) 3 else 1
        }
        val sectionIdx = if (headerRowIdx >= 0) {
            header.indexOfFirst { it.contains("section") }
        } else {
            if (seqIdx >= 0 || codeIdx >= 0) 4 else 2
        }
        val idIdx = if (headerRowIdx >= 0) {
            header.indexOfFirst { it.contains("learner id") || it.contains("lrn") || it == "id" }
        } else {
            if (seqIdx >= 0 || codeIdx >= 0) 5 else 3
        }

        return dataRows.mapNotNull { cols ->
            val name = cols.getOrNull(nameIdx)?.trim().orEmpty()
            if (name.isBlank() || name.lowercase(Locale.US) in nameHeaderTokens) return@mapNotNull null

            val rawSeq = if (seqIdx >= 0) cols.getOrNull(seqIdx)?.trim().orEmpty() else ""
            val rawCode = if (codeIdx >= 0) cols.getOrNull(codeIdx)?.trim().orEmpty() else ""
            val parsedSeq = parseSequenceNumber(rawSeq) ?: parseSequenceFromCode(rawCode)

            val gradeRaw = if (gradeIdx >= 0) cols.getOrNull(gradeIdx)?.trim().orEmpty() else ""
            val gradeLevel = if (gradeRaw.isBlank()) {
                GradeLevel.fromCode(fallbackGradeCode)
            } else {
                GradeLevel.fromInput(gradeRaw)
            }
            val rawSection = if (sectionIdx >= 0) cols.getOrNull(sectionIdx)?.trim().orEmpty() else ""
            val section = rawSection.ifBlank { fallbackSection.trim() }
            val lrn = if (idIdx >= 0) cols.getOrNull(idIdx)?.trim().orEmpty() else ""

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

    private fun mapRowsToBulkClassImport(
        rows: List<List<String>>,
        fallbackGradeCode: String,
        fallbackSection: String = ""
    ): BulkClassImportData {
        if (rows.isEmpty()) return BulkClassImportData(emptyList(), emptyList())

        val nameHeaderTokens = setOf(
            "complete name",
            "learner name",
            "learners name",
            "full name",
            "student name",
            "name",
            "learner",
            "learners"
        )
        val headerRowIdx = rows.indexOfFirst { cols ->
            val lowerCells = cols.map { it.trim().removePrefix("\uFEFF").lowercase(Locale.US) }
            val hasNameHeader = lowerCells.any { it in nameHeaderTokens }
            val hasSecondaryHeader = lowerCells.any {
                it == "unique number" || it == "unique sheet code" || it == "sheet code" ||
                    it == "grade level" || it == "grade" || it == "section" ||
                    it == "learner id" || it == "lrn" || it == "id"
            }
            val hasClassHeader = lowerCells.any { it == "grade level" || it == "grade" } &&
                lowerCells.any { it == "section" }
            hasClassHeader || (hasNameHeader && (hasSecondaryHeader || cols.count { it.isNotBlank() } <= 2))
        }

        val header = if (headerRowIdx >= 0) {
            rows[headerRowIdx].map { it.trim().removePrefix("\uFEFF").lowercase(Locale.US) }
        } else {
            emptyList()
        }
        val dataRows = if (headerRowIdx >= 0) rows.drop(headerRowIdx + 1) else rows

        val seqIdx = header.indexOfFirst { it == "unique number" || it == "no" || it == "#" || it == "number" }
        val codeIdx = header.indexOfFirst { it.contains("sheet code") || it.contains("unique sheet") || it == "code" }
        val nameIdx = if (headerRowIdx >= 0) {
            header.indexOfFirst { it in nameHeaderTokens }
        } else {
            if (seqIdx >= 0 || codeIdx >= 0) 2 else 0
        }
        val gradeIdx = if (headerRowIdx >= 0) {
            header.indexOfFirst { it.contains("grade") }
        } else {
            if (seqIdx >= 0 || codeIdx >= 0) 3 else 1
        }
        val sectionIdx = if (headerRowIdx >= 0) {
            header.indexOfFirst { it.contains("section") }
        } else {
            if (seqIdx >= 0 || codeIdx >= 0) 4 else 2
        }
        val idIdx = if (headerRowIdx >= 0) {
            header.indexOfFirst { it.contains("learner id") || it.contains("lrn") || it == "id" }
        } else {
            if (seqIdx >= 0 || codeIdx >= 0) 5 else 3
        }

        val classesMap = linkedMapOf<String, ClassSectionConfig>()
        val learnersList = mutableListOf<LearnerEntity>()

        for (cols in dataRows) {
            val name = if (nameIdx >= 0) cols.getOrNull(nameIdx)?.trim().orEmpty() else ""
            if (name.lowercase(Locale.US) in nameHeaderTokens) continue

            val gradeRaw = if (gradeIdx >= 0) cols.getOrNull(gradeIdx)?.trim().orEmpty() else ""
            if (gradeRaw.equals("grade level", ignoreCase = true) || gradeRaw.equals("grade", ignoreCase = true)) continue
            val gradeLevel = if (gradeRaw.isBlank()) {
                GradeLevel.fromCode(fallbackGradeCode)
            } else {
                GradeLevel.fromInput(gradeRaw)
            }

            val rawSection = if (sectionIdx >= 0) cols.getOrNull(sectionIdx)?.trim().orEmpty() else ""
            if (rawSection.equals("section", ignoreCase = true)) continue
            val section = rawSection.ifBlank { fallbackSection.trim() }

            if (section.isNotBlank()) {
                val classKey = "${gradeLevel.code}|${section.lowercase(Locale.US)}"
                classesMap.putIfAbsent(classKey, ClassSectionConfig(gradeLevel.code, section))
            }

            if (name.isNotBlank()) {
                val lrn = if (idIdx >= 0) cols.getOrNull(idIdx)?.trim().orEmpty() else ""
                learnersList.add(
                    LearnerEntity(
                        fullName = name,
                        gradeLevelCode = gradeLevel.code,
                        section = section,
                        learnerNumberId = lrn
                    )
                )
            }
        }

        return BulkClassImportData(
            classes = classesMap.values.toList(),
            learners = learnersList
        )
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
        val cleanLine = line.removePrefix("\uFEFF")
        val delimiter = detectCsvDelimiter(cleanLine)
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < cleanLine.length) {
            val c = cleanLine[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < cleanLine.length && cleanLine[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == delimiter && !inQuotes -> {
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

    private fun detectCsvDelimiter(line: String): Char {
        var inQuotes = false
        var commas = 0
        var semicolons = 0
        var tabs = 0
        for (c in line) {
            when (c) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) commas++
                ';' -> if (!inQuotes) semicolons++
                '\t' -> if (!inQuotes) tabs++
            }
        }
        return when {
            commas > 0 -> ','
            semicolons > 0 -> ';'
            tabs > 0 -> '\t'
            else -> ','
        }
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
