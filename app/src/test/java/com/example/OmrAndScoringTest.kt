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
}
