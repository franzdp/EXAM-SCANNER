package com.example

import com.example.data.local.ExamEntity
import com.example.data.local.LearnerEntity
import com.example.data.local.ScanResultEntity
import com.example.data.model.DetectedItemAnswer
import com.example.data.model.ExamType
import com.example.data.model.GradeLevel
import com.example.data.model.QuestionType
import com.example.domain.export.ExcelWorkbookCodec
import com.example.domain.scoring.ScoringEngine
import com.example.domain.scoring.SheetCodeGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PureDomainLogicTest {

    @Test
    fun `name-only CSV without subject imports learners cleanly using selected grade and section`() {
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

    @Test
    fun `name-only CSV ignores Grade and Section header row and supports multi-column CSV without subject`() {
        val csvWithoutSubject = """
            Complete Name,Grade Level,Section,Learner ID
            "Alvarez, Pedro",Grade 4,Mabini,4001
            "Bautista, Ana",4,Mabini,4002
        """.trimIndent()

        val parsed = csvWithoutSubject.byteInputStream(Charsets.UTF_8).use { stream ->
            ExcelWorkbookCodec.parseLearnersFromStream(
                inputStream = stream,
                fileNameOrMime = "learners.csv",
                fallbackGradeCode = "1",
                fallbackSection = "Fallback"
            )
        }

        assertEquals(2, parsed.size)
        assertEquals("Alvarez, Pedro", parsed[0].fullName)
        assertEquals("4", parsed[0].gradeLevelCode)
        assertEquals("Mabini", parsed[0].section)
        assertEquals("4001", parsed[0].learnerNumberId)
        assertEquals("Bautista, Ana", parsed[1].fullName)
        assertEquals("4", parsed[1].gradeLevelCode)
        assertEquals("Mabini", parsed[1].section)
        assertEquals("4002", parsed[1].learnerNumberId)
    }

    @Test
    fun `sheet code generator and scoring engine work accurately`() {
        assertEquals(
            "SCI5_T1ST2_001",
            SheetCodeGenerator.generateLearnerSheetCode("SCI", GradeLevel.GRADE_5, "Term 1", ExamType.ST2, 1)
        )
        val key = (1..10).associateWith { "A" }
        val detected = (1..10).map { idx ->
            DetectedItemAnswer(idx, QuestionType.MCQ, if (idx <= 8) "A" else "B")
        }
        val (breakdown, _) = ScoringEngine.evaluateSheet(detected, key, 10)
        assertEquals(8, breakdown.correctCount)
        assertEquals(2, breakdown.incorrectCount)
        assertEquals(80.0f, breakdown.percentage, 0.01f)
    }

    @Test
    fun `detectExamMismatch flags wrong subject paper scanned`() {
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
        val englishExam = scienceExam.copy(id = 2L, examUuid = "uuid-eng", subjectName = "English", subjectCode = "ENG")
        val mismatch = SheetCodeGenerator.detectExamMismatch(
            expectedExam = scienceExam,
            qrPayload = SheetCodeGenerator.ParsedQrPayload(examId = 2L, sheetCode = "ENG5_T1ST2_001"),
            detectedExam = englishExam
        )
        assertNotNull(mismatch)
        assertTrue(mismatch!!.reason.contains("Science"))
        assertTrue(mismatch.reason.contains("English"))
        assertNull(
            SheetCodeGenerator.detectExamMismatch(
                expectedExam = scienceExam,
                qrPayload = SheetCodeGenerator.ParsedQrPayload(examId = 1L, sheetCode = "SCI5_T1ST2_001"),
                detectedExam = scienceExam
            )
        )
        assertNull(
            SheetCodeGenerator.detectExamMismatch(
                expectedExam = null,
                qrPayload = SheetCodeGenerator.ParsedQrPayload(examId = 2L, sheetCode = "ENG5_T1ST2_001"),
                detectedExam = englishExam
            )
        )
    }

    @Test
    fun `fixed sample CSV template preserves quoted comma names and aligns all 4 columns`() {
        val templateContent = ExcelWorkbookCodec.buildSampleLearnersCsvContent()
        val parsed = templateContent.byteInputStream(Charsets.UTF_8).use { stream ->
            ExcelWorkbookCodec.parseBulkClassesAndLearnersFromStream(
                inputStream = stream,
                fileNameOrMime = "Bagacay_Learners_Template.csv"
            )
        }

        assertEquals(2, parsed.classes.size)
        assertEquals("5", parsed.classes[0].gradeLevelCode)
        assertEquals("Rizal", parsed.classes[0].sectionName)
        assertEquals("6", parsed.classes[1].gradeLevelCode)
        assertEquals("Bonifacio", parsed.classes[1].sectionName)

        assertEquals(3, parsed.learners.size)
        assertEquals("Dela Cruz, Juan M.", parsed.learners[0].fullName)
        assertEquals("5", parsed.learners[0].gradeLevelCode)
        assertEquals("Rizal", parsed.learners[0].section)
        assertEquals("001", parsed.learners[0].learnerNumberId)

        assertEquals("Santos, Maria Clara", parsed.learners[1].fullName)
        assertEquals("5", parsed.learners[1].gradeLevelCode)
        assertEquals("Rizal", parsed.learners[1].section)
        assertEquals("002", parsed.learners[1].learnerNumberId)

        assertEquals("Reyes, Jose P.", parsed.learners[2].fullName)
        assertEquals("6", parsed.learners[2].gradeLevelCode)
        assertEquals("Bonifacio", parsed.learners[2].section)
        assertEquals("001", parsed.learners[2].learnerNumberId)
    }

    @Test
    fun `bulk CSV import supports class-only rows and semicolon delimiter`() {
        val bulkCsv = """
            Complete Name;Grade Level;Section;Learner ID
            ;Grade 3;Mabini;
            ;Grade 4;Luna;
            "Cruz, Elena";Grade 5;Rizal;105
        """.trimIndent()

        val parsed = bulkCsv.byteInputStream(Charsets.UTF_8).use { stream ->
            ExcelWorkbookCodec.parseBulkClassesAndLearnersFromStream(
                inputStream = stream,
                fileNameOrMime = "bulk_classes.csv"
            )
        }

        assertEquals(3, parsed.classes.size)
        assertEquals("3", parsed.classes[0].gradeLevelCode)
        assertEquals("Mabini", parsed.classes[0].sectionName)
        assertEquals("4", parsed.classes[1].gradeLevelCode)
        assertEquals("Luna", parsed.classes[1].sectionName)
        assertEquals("5", parsed.classes[2].gradeLevelCode)
        assertEquals("Rizal", parsed.classes[2].sectionName)

        assertEquals(1, parsed.learners.size)
        assertEquals("Cruz, Elena", parsed.learners[0].fullName)
        assertEquals("105", parsed.learners[0].learnerNumberId)
    }

    @Test
    fun `resolveLearnerScanMap records scores under specific subjects for numbered sheets and re-imported learners`() {
        val sciExam = ExamEntity(
            id = 10L,
            examUuid = "u-sci",
            schoolName = "BAGACAY ELEMENTARY SCHOOL",
            teacherName = "Teacher A",
            subjectName = "Science",
            subjectCode = "SCI",
            gradeLevelCode = "5",
            section = "Rizal",
            termLabel = "Term 1",
            examTypeCode = "ST2",
            mcqCount = 20,
            mcqChoicesCount = 4,
            tfCount = 0,
            totalItems = 20,
            examDateMillis = 1_700_000_000_000L
        )
        val engExam = sciExam.copy(
            id = 20L,
            examUuid = "u-eng",
            subjectName = "English",
            subjectCode = "ENG"
        )
        val learner1 = LearnerEntity(
            id = 101L,
            fullName = "Dela Cruz, Juan",
            gradeLevelCode = "5",
            section = "Rizal",
            learnerNumberId = "001"
        )
        val learner2 = LearnerEntity(
            id = 102L,
            fullName = "Santos, Maria",
            gradeLevelCode = "5",
            section = "Rizal",
            learnerNumberId = "002"
        )

        // Numbered sheet scan with learnerId = null -> resolves via _001 to learner1 under Science
        val sciScanNumbered = ScanResultEntity(
            id = 1L,
            examId = 10L,
            sheetCode = "SCI5_T1ST2_001",
            learnerId = null,
            learnerName = "Learner #1",
            gradeSection = "Grade 5 - Rizal",
            detectedAnswersJson = "[]",
            correctCount = 18,
            incorrectCount = 2,
            unansweredCount = 0,
            needsReviewCount = 0,
            totalItems = 20,
            percentage = 90f,
            keyVersionUsed = 1,
            originalCorrectCount = 18,
            originalPercentage = 90f,
            originalKeyVersion = 1
        )
        // Stale learnerId (after CSV re-import) -> resolves via normalized name to learner2 under English
        val engScanStaleId = ScanResultEntity(
            id = 2L,
            examId = 20L,
            sheetCode = "ENG5_T1ST2_002",
            learnerId = 999L,
            learnerName = "  santos,   maria  ",
            gradeSection = "Grade 5 - Rizal",
            detectedAnswersJson = "[]",
            correctCount = 16,
            incorrectCount = 4,
            unansweredCount = 0,
            needsReviewCount = 0,
            totalItems = 20,
            percentage = 80f,
            keyVersionUsed = 1,
            originalCorrectCount = 16,
            originalPercentage = 80f,
            originalKeyVersion = 1
        )

        val resolved = ScoringEngine.resolveLearnerScanMap(
            learners = listOf(learner1, learner2),
            exams = listOf(sciExam, engExam),
            results = listOf(sciScanNumbered, engScanStaleId)
        )

        assertEquals(18, resolved[10L to 101L]?.correctCount)
        assertEquals(16, resolved[20L to 102L]?.correctCount)
        assertNull(resolved[10L to 102L])
        assertNull(resolved[20L to 101L])

        val singleMatched = ScoringEngine.resolveSingleLearnerForScan(
            exam = sciExam,
            sheet = null,
            sheetCode = "SCI5_T1ST2_001",
            allLearners = listOf(learner1, learner2)
        )
        assertEquals(101L, singleMatched?.id)
    }

    @Test
    fun `resolveExamForQr and detectExamMismatch support recreated exams with different database ids`() {
        val mathGrade6Exam = ExamEntity(
            id = 1L,
            examUuid = "uuid-mat6",
            schoolName = "BAGACAY ELEMENTARY SCHOOL",
            teacherName = "Teacher M",
            subjectName = "Mathematics",
            subjectCode = "MAT",
            gradeLevelCode = "6",
            section = "Bonifacio",
            termLabel = "Term 2",
            examTypeCode = "TE",
            mcqCount = 30,
            mcqChoicesCount = 4,
            tfCount = 10,
            totalItems = 40,
            examDateMillis = 1_700_000_000_000L
        )
        val englishGrade6Exam = mathGrade6Exam.copy(
            id = 2L,
            examUuid = "uuid-eng6",
            subjectName = "English",
            subjectCode = "ENG"
        )

        // Sheet was generated earlier or on another device when examId was 9L (not present on this device)
        val scannedMathQr = SheetCodeGenerator.ParsedQrPayload(examId = 9L, sheetCode = "MAT6_T2TE_024")
        val autoDetected = SheetCodeGenerator.resolveExamForQr(
            qrPayload = scannedMathQr,
            exams = listOf(mathGrade6Exam, englishGrade6Exam)
        )
        assertEquals(1L, autoDetected?.id)
        assertNull(
            SheetCodeGenerator.detectExamMismatch(
                expectedExam = mathGrade6Exam,
                qrPayload = scannedMathQr,
                detectedExam = autoDetected
            )
        )

        // Even if examId=2L happens to belong to English locally, MAT6_T2TE_024 still resolves to Math!
        val crossIdMathQr = SheetCodeGenerator.ParsedQrPayload(examId = 2L, sheetCode = "MAT6_T2TE_024")
        val resolvedCrossId = SheetCodeGenerator.resolveExamForQr(
            qrPayload = crossIdMathQr,
            exams = listOf(mathGrade6Exam, englishGrade6Exam),
            preferredExam = mathGrade6Exam
        )
        assertEquals(1L, resolvedCrossId?.id)
        assertNull(
            SheetCodeGenerator.detectExamMismatch(
                expectedExam = mathGrade6Exam,
                qrPayload = crossIdMathQr,
                detectedExam = resolvedCrossId
            )
        )

        // Genuine wrong paper (ENG6_T2TE_001 scanned while Mathematics selected) MUST still trigger mismatch warning
        val wrongEnglishQr = SheetCodeGenerator.ParsedQrPayload(examId = 9L, sheetCode = "ENG6_T2TE_001")
        val detectedWrongExam = SheetCodeGenerator.resolveExamForQr(
            qrPayload = wrongEnglishQr,
            exams = listOf(mathGrade6Exam, englishGrade6Exam),
            preferredExam = mathGrade6Exam
        )
        assertEquals(2L, detectedWrongExam?.id)
        val mismatch = SheetCodeGenerator.detectExamMismatch(
            expectedExam = mathGrade6Exam,
            qrPayload = wrongEnglishQr,
            detectedExam = detectedWrongExam
        )
        assertNotNull(mismatch)
        assertTrue(mismatch!!.reason.contains("Mathematics"))
        assertTrue(mismatch.reason.contains("English"))
    }
}
