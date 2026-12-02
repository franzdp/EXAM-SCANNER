package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AnswerSheetEntity
import com.example.data.local.ExamEntity
import com.example.data.local.LearnerEntity
import com.example.data.model.DetectedItemAnswer
import com.example.data.model.ExamType
import com.example.data.model.GradeLevel
import com.example.data.model.QuestionType
import com.example.data.model.ReviewReason
import com.example.data.model.ScanSensitivity
import com.example.domain.export.ExcelWorkbookCodec
import com.example.domain.omr.AlignmentStatus
import com.example.domain.omr.OmrScannerEngine
import com.example.domain.omr.PdfAnswerSheetGenerator
import com.example.domain.scoring.ScoringEngine
import com.example.domain.scoring.SheetCodeGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OmrAndScoringTest {

    @Test
    fun `sheet code generator produces exact expected formats`() {
        assertEquals(
            "SCI5_T1ST2_001",
            SheetCodeGenerator.generateLearnerSheetCode("SCI", GradeLevel.GRADE_5, "Term 1", ExamType.ST2, 1)
        )
        assertEquals(
            "MAT6_T1ST1_001",
            SheetCodeGenerator.generateLearnerSheetCode("MAT", GradeLevel.GRADE_6, "Term 1", ExamType.ST1, 1)
        )
        assertEquals(
            "ENG4_T2TE_001",
            SheetCodeGenerator.generateLearnerSheetCode("ENG", GradeLevel.GRADE_4, "Term 2", ExamType.TE, 1)
        )
        assertEquals(
            "FIL3_T1ST2_015",
            SheetCodeGenerator.generateLearnerSheetCode("FIL", GradeLevel.GRADE_3, "Term 1", ExamType.ST2, 15)
        )
    }

    @Test
    fun `scoring engine computes exact percentage and breakdown`() {
        val key = (1..40).associateWith { if (it <= 30) "A" else "T" }
        val detected = (1..40).map { idx ->
            val ans = when {
                idx <= 35 -> key[idx]
                idx <= 39 -> if (idx <= 30) "B" else "F"
                else -> null
            }
            DetectedItemAnswer(
                itemNumber = idx,
                questionType = if (idx <= 30) QuestionType.MCQ else QuestionType.TRUE_FALSE,
                selectedAnswer = ans
            )
        }
        val (breakdown, _) = ScoringEngine.evaluateSheet(detected, key, 40)
        assertEquals(35, breakdown.correctCount)
        assertEquals(4, breakdown.incorrectCount)
        assertEquals(1, breakdown.unansweredCount)
        assertEquals(87.50f, breakdown.percentage, 0.01f)
    }

    @Test
    fun `omr scanner reads generated sheet QR, 4 corners, teacher header, and shaded bubbles end-to-end`() {
        val exam = ExamEntity(
            id = 7L,
            examUuid = "uuid-7",
            schoolName = "BAGACAY ELEMENTARY SCHOOL",
            teacherName = "Maria C. Santos",
            subjectName = "Science",
            subjectCode = "SCI",
            gradeLevelCode = "5",
            section = "Rizal",
            termLabel = "Term 1",
            examTypeCode = "ST2",
            mcqCount = 10,
            mcqChoicesCount = 4,
            tfCount = 5,
            totalItems = 15,
            layoutType = "STANDARD",
            examDateMillis = 1_700_000_000_000L
        )
        val sheet = AnswerSheetEntity(
            id = 101L,
            examId = 7L,
            learnerId = 1L,
            learnerNameSnapshot = "Juan Dela Cruz",
            gradeSectionSnapshot = "Grade 5 - Rizal",
            sequenceNumber = 1,
            sheetCode = "SCI5_T1ST2_001",
            isAnswerKeySheet = false
        )
        val shaded = mapOf(
            1 to "A",
            2 to "B",
            3 to "C",
            4 to "D",
            5 to "A",
            6 to "B",
            7 to "C",
            8 to "D",
            9 to "A",
            // item 10 intentionally left blank
            11 to "T",
            12 to "F",
            13 to "T",
            14 to "F",
            15 to "T"
        )
        val renderedBitmap = PdfAnswerSheetGenerator.renderSheetToBitmap(
            exam = exam,
            sheet = sheet,
            scale = 2.0f,
            preShadedAnswers = shaded
        )

        val output = OmrScannerEngine.processSheetBitmap(
            sourceBitmap = renderedBitmap,
            knownExam = null,
            examLookup = { id -> if (id == 7L) exam else null },
            sensitivity = ScanSensitivity.BALANCED
        )

        assertTrue(output.errorMessage ?: "ok", output.success)
        assertEquals(AlignmentStatus.ALIGNED_4_CORNERS, output.alignmentStatus)
        assertNotNull(output.qrPayload)
        assertEquals("SCI5_T1ST2_001", output.qrPayload?.sheetCode)
        assertEquals(15, output.detectedAnswers.size)

        val byItem = output.detectedAnswers.associateBy { it.itemNumber }
        shaded.forEach { (itemNo, expectedChoice) ->
            assertEquals(
                "Mismatch on item $itemNo (status=${output.alignmentStatus}, corners=${output.detectedCorners}, ratios=${byItem[itemNo]?.fillRatios})",
                expectedChoice,
                byItem[itemNo]?.selectedAnswer
            )
            assertEquals(ReviewReason.NONE, byItem[itemNo]?.reviewReason)
        }
        assertNull("Item 10 should be detected as blank", byItem[10]?.selectedAnswer)
    }

    @Test
    fun `editable excel learner form exports and re-imports learner names and unique numbers`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val exam = ExamEntity(
            id = 12L,
            examUuid = "uuid-12",
            schoolName = "BAGACAY ELEMENTARY SCHOOL",
            teacherName = "Elena R. Reyes",
            subjectName = "Science",
            subjectCode = "SCI",
            gradeLevelCode = "5",
            section = "Bonifacio",
            termLabel = "Term 1",
            examTypeCode = "ST2",
            mcqCount = 30,
            mcqChoicesCount = 4,
            tfCount = 10,
            totalItems = 40,
            layoutType = "STANDARD",
            examDateMillis = 1_700_000_000_000L
        )
        val prefilled = listOf(
            LearnerEntity(id = 1L, fullName = "Dela Cruz, Juan", gradeLevelCode = "5", section = "Bonifacio", learnerNumberId = "1001"),
            LearnerEntity(id = 2L, fullName = "Santos, Ana", gradeLevelCode = "5", section = "Bonifacio", learnerNumberId = "1002")
        )

        val xlsxFile = ExcelWorkbookCodec.generateEditableLearnerFormXlsx(
            context = context,
            exam = exam,
            existingLearners = prefilled,
            totalRows = 15
        )
        assertTrue(xlsxFile.exists() && xlsxFile.length() > 0L)

        val parsed = xlsxFile.inputStream().use { stream ->
            ExcelWorkbookCodec.parseLearnerFormEntriesFromStream(
                inputStream = stream,
                fileNameOrMime = xlsxFile.name,
                fallbackGradeCode = "5"
            )
        }

        assertEquals(2, parsed.size)
        assertEquals(1, parsed[0].sequenceNumber)
        assertEquals("SCI5_T1ST2_001", parsed[0].sheetCode)
        assertEquals("Dela Cruz, Juan", parsed[0].learner.fullName)
        assertEquals("Bonifacio", parsed[0].learner.section)
        assertEquals(2, parsed[1].sequenceNumber)
        assertEquals("SCI5_T1ST2_002", parsed[1].sheetCode)
        assertEquals("Santos, Ana", parsed[1].learner.fullName)
    }

    @Test
    fun `detectExamMismatch warns when English sheet is scanned while Science exam is selected`() {
        val scienceExam = ExamEntity(
            id = 1L,
            examUuid = "uuid-sci",
            schoolName = "BAGACAY ELEMENTARY SCHOOL",
            teacherName = "Teacher A",
            subjectName = "Science",
            subjectCode = "SCI",
            gradeLevelCode = "5",
            section = "Rizal",
            termLabel = "Term 1",
            examTypeCode = "ST2",
            mcqCount = 30,
            mcqChoicesCount = 4,
            tfCount = 10,
            totalItems = 40,
            layoutType = "STANDARD",
            examDateMillis = 1_700_000_000_000L
        )
        val englishExam = scienceExam.copy(
            id = 2L,
            examUuid = "uuid-eng",
            subjectName = "English",
            subjectCode = "ENG"
        )

        val englishQr = SheetCodeGenerator.ParsedQrPayload(examId = 2L, sheetCode = "ENG5_T1ST2_001")
        val mismatch = SheetCodeGenerator.detectExamMismatch(
            expectedExam = scienceExam,
            qrPayload = englishQr,
            detectedExam = englishExam
        )
        assertNotNull(mismatch)
        assertTrue(mismatch!!.reason.contains("Science"))
        assertTrue(mismatch.reason.contains("English"))
        assertTrue(mismatch.reason.contains("ENG5_T1ST2_001"))

        val scienceQr = SheetCodeGenerator.ParsedQrPayload(examId = 1L, sheetCode = "SCI5_T1ST2_001")
        val noMismatch = SheetCodeGenerator.detectExamMismatch(
            expectedExam = scienceExam,
            qrPayload = scienceQr,
            detectedExam = scienceExam
        )
        assertNull(noMismatch)
    }

    @Test
    fun `item analysis computes option counts, common distractor, mastery remarks, and generates Excel report`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val exam = ExamEntity(
            id = 33L,
            examUuid = "uuid-33",
            schoolName = "BAGACAY ELEMENTARY SCHOOL",
            teacherName = "Teacher Elena",
            subjectName = "Mathematics",
            subjectCode = "MAT",
            gradeLevelCode = "5",
            section = "Rizal",
            termLabel = "Term 1",
            examTypeCode = "ST2",
            mcqCount = 2,
            mcqChoicesCount = 4,
            tfCount = 1,
            totalItems = 3,
            layoutType = "STANDARD",
            examDateMillis = 1_700_000_000_000L
        )
        val key = mapOf(1 to "A", 2 to "B", 3 to "T")
        val scan1 = com.example.data.local.ScanResultEntity(
            examId = 33L,
            sheetCode = "MAT5_T1ST2_001",
            learnerName = "Learner 1",
            gradeSection = "Grade 5 - Rizal",
            correctCount = 2,
            incorrectCount = 1,
            unansweredCount = 0,
            needsReviewCount = 0,
            totalItems = 3,
            percentage = 66.67f,
            keyVersionUsed = 1,
            originalCorrectCount = 2,
            originalPercentage = 66.67f,
            originalKeyVersion = 1,
            detectedAnswersJson = ScoringEngine.encodeDetectedAnswers(
                listOf(
                    DetectedItemAnswer(1, QuestionType.MCQ, "A"),
                    DetectedItemAnswer(2, QuestionType.MCQ, "C"),
                    DetectedItemAnswer(3, QuestionType.TRUE_FALSE, "T")
                )
            )
        )
        val scan2 = scan1.copy(
            sheetCode = "MAT5_T1ST2_002",
            learnerName = "Learner 2",
            correctCount = 1,
            incorrectCount = 2,
            percentage = 33.33f,
            detectedAnswersJson = ScoringEngine.encodeDetectedAnswers(
                listOf(
                    DetectedItemAnswer(1, QuestionType.MCQ, "A"),
                    DetectedItemAnswer(2, QuestionType.MCQ, "C"),
                    DetectedItemAnswer(3, QuestionType.TRUE_FALSE, "F")
                )
            )
        )

        val summary = ScoringEngine.computeClassAnalytics(
            exam = exam,
            answerKey = key,
            results = listOf(scan1, scan2),
            totalAssignedSheets = 2,
            passingThresholdPercent = 75f
        )

        assertEquals(3, summary.itemStats.size)
        val item1 = summary.itemStats[0]
        val item2 = summary.itemStats[1]
        val item3 = summary.itemStats[2]

        assertEquals(100f, item1.correctRatePercent, 0.01f)
        assertEquals(com.example.data.model.ItemDifficultyLevel.MASTERED, item1.difficultyLevel)
        assertEquals(0f, item2.correctRatePercent, 0.01f)
        assertEquals(com.example.data.model.ItemDifficultyLevel.NEEDS_RETEACHING, item2.difficultyLevel)
        assertEquals("C (2)", item2.mostCommonDistractor)
        assertEquals(2, item2.optionCounts["C"])
        assertEquals(50f, item3.correctRatePercent, 0.01f)
        assertEquals(com.example.data.model.ItemDifficultyLevel.MODERATE, item3.difficultyLevel)

        val xlsxFile = ExcelWorkbookCodec.exportItemAnalysisXlsx(context, exam, summary)
        assertTrue(xlsxFile.exists() && xlsxFile.length() > 0L)
        java.util.zip.ZipInputStream(xlsxFile.inputStream()).use { zis ->
            val entries = mutableMapOf<String, String>()
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name.endsWith(".xml")) {
                    entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
            val sheet1 = entries["xl/worksheets/sheet1.xml"].orEmpty()
            val sheet2 = entries["xl/worksheets/sheet2.xml"].orEmpty()
            assertTrue(sheet1.contains("PER-EXAM ITEM ANALYSIS REPORT"))
            assertTrue(sheet1.contains("Needs Reteaching"))
            assertTrue(sheet1.contains("C (2)"))
            assertTrue(sheet2.contains("Priority Items Requiring Review or Reteaching"))
        }
    }

    @Test
    fun `name-only CSV without subject imports cleanly using selected class grade and section`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val sampleCsv = ExcelWorkbookCodec.createSampleLearnersCsv(context)
        assertTrue(!sampleCsv.readLines().first().contains("Subject", ignoreCase = true))

        val namesOnlyCsv = """
            Complete Name
            "Dela Cruz, Juan"
            Maria Clara Santos
            "Reyes, Jose P."
        """.trimIndent()

        val parsed = namesOnlyCsv.byteInputStream(Charsets.UTF_8).use { stream ->
            ExcelWorkbookCodec.parseLearnersFromStream(
                inputStream = stream,
                fileNameOrMime = "grade5_rizal_names.csv",
                fallbackGradeCode = "5",
                fallbackSection = "Rizal"
            )
        }

        assertEquals(3, parsed.size)
        assertEquals("Dela Cruz, Juan", parsed[0].fullName)
        assertEquals("5", parsed[0].gradeLevelCode)
        assertEquals("Rizal", parsed[0].section)
        assertEquals("Maria Clara Santos", parsed[1].fullName)
        assertEquals("Rizal", parsed[1].section)
        assertEquals("Reyes, Jose P.", parsed[2].fullName)
        assertEquals("5", parsed[2].gradeLevelCode)
    }
}
