package com.example.domain.scoring

import com.example.data.local.AnswerSheetEntity
import com.example.data.local.ExamEntity
import com.example.data.local.LearnerEntity
import com.example.data.model.ExamType
import com.example.data.model.GradeLevel
import com.example.data.model.SubjectConfig
import java.util.Locale

object SheetCodeGenerator {

    const val ANSWER_KEY_CODE = "AS_KEY"

    data class ExamMismatchWarning(
        val expectedExam: ExamEntity,
        val detectedExam: ExamEntity?,
        val scannedSheetCode: String,
        val reason: String
    )

    fun resolveSubjectCode(subjectName: String, subjects: List<SubjectConfig>): String {
        val matched = subjects.firstOrNull {
            it.name.equals(subjectName.trim(), ignoreCase = true)
        }
        if (matched != null && matched.code.isNotBlank()) {
            return matched.code.uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "").take(4)
        }
        val words = subjectName.trim()
            .uppercase(Locale.US)
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        return when {
            words.isEmpty() -> "SUB"
            words.size == 1 -> words[0].replace(Regex("[^A-Z0-9]"), "").take(3).padEnd(3, 'X')
            else -> words.mapNotNull { it.firstOrNull { ch -> ch.isLetterOrDigit() } }
                .joinToString("")
                .take(4)
        }
    }

    fun resolveTermCode(termLabel: String): String {
        val digits = Regex("\\d+").find(termLabel)?.value
        return if (digits != null) {
            "T$digits"
        } else {
            val cleaned = termLabel.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "")
            if (cleaned.startsWith("T")) cleaned.take(3) else "T${cleaned.take(2).ifEmpty { "1" }}"
        }
    }

    /**
     * Generates code in exact format:
     * SUBJECT + GRADE + TERM + EXAM TYPE + LEARNER NUMBER
     * Example: SCI5_T1ST2_001, MAT6_T1ST1_001, ENG4_T2TE_001, FIL3_T1ST2_015
     */
    fun generateLearnerSheetCode(
        subjectCode: String,
        gradeLevel: GradeLevel,
        termLabel: String,
        examType: ExamType,
        learnerSequenceNumber: Int
    ): String {
        val cleanSub = subjectCode.uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "").ifEmpty { "SUB" }
        val gradePart = gradeLevel.code.uppercase(Locale.US)
        val termPart = resolveTermCode(termLabel)
        val typePart = examType.code.uppercase(Locale.US)
        val numberPart = String.format(Locale.US, "%03d", learnerSequenceNumber.coerceAtLeast(1))
        return "${cleanSub}${gradePart}_${termPart}${typePart}_${numberPart}"
    }

    fun examSheetPrefix(exam: ExamEntity): String = generateLearnerSheetCode(
        subjectCode = exam.subjectCode,
        gradeLevel = GradeLevel.fromCode(exam.gradeLevelCode),
        termLabel = exam.termLabel,
        examType = ExamType.fromCode(exam.examTypeCode),
        learnerSequenceNumber = 1
    ).substringBeforeLast("_")

    fun buildQrPayload(examId: Long, sheetCode: String): String =
        "BES|v1|$examId|$sheetCode"

    data class ParsedQrPayload(
        val examId: Long,
        val sheetCode: String
    )

    fun parseQrPayload(raw: String): ParsedQrPayload? {
        val parts = raw.trim().split("|")
        if (parts.size != 4 || parts[0] != "BES" || parts[1] != "v1") return null
        val examId = parts[2].toLongOrNull() ?: return null
        val code = parts[3].trim()
        if (code.isEmpty()) return null
        return ParsedQrPayload(examId = examId, sheetCode = code)
    }

    /**
     * Resolves a scanned QR payload to an ExamEntity on this device.
     * Matches by database ID when valid for the scanned sheet code prefix, and falls back
     * to matching the sheet code prefix (e.g. MAT6_T2TE) when an identical exam was
     * recreated or printed on another device with a different database examId.
     */
    fun resolveExamForQr(
        qrPayload: ParsedQrPayload?,
        exams: List<ExamEntity>,
        preferredExam: ExamEntity? = null,
        allSheets: List<AnswerSheetEntity> = emptyList(),
        learners: List<LearnerEntity> = emptyList()
    ): ExamEntity? {
        if (qrPayload == null || exams.isEmpty()) return null
        val cleanCode = qrPayload.sheetCode.trim()
        val isKey = cleanCode.equals(ANSWER_KEY_CODE, ignoreCase = true)
        val scannedPrefix = cleanCode.substringBeforeLast("_", "")

        val byId = exams.firstOrNull { it.id == qrPayload.examId }
        if (byId != null) {
            if (isKey || scannedPrefix.isBlank() || examSheetPrefix(byId).equals(scannedPrefix, ignoreCase = true)) {
                return byId
            }
        }

        if (!isKey && scannedPrefix.isNotBlank()) {
            val prefixMatches = exams.filter { examSheetPrefix(it).equals(scannedPrefix, ignoreCase = true) }
            if (prefixMatches.isNotEmpty()) {
                if (preferredExam != null && prefixMatches.any { it.id == preferredExam.id }) {
                    return preferredExam
                }
                if (prefixMatches.size == 1) {
                    return prefixMatches.first()
                }
                allSheets.firstOrNull { s ->
                    s.sheetCode.equals(cleanCode, ignoreCase = true) && prefixMatches.any { it.id == s.examId }
                }?.let { sheet ->
                    prefixMatches.firstOrNull { it.id == sheet.examId }?.let { return it }
                }

                val seqNum = cleanCode.substringAfterLast("_", "").toIntOrNull()?.takeIf { it > 0 }
                if (seqNum != null && learners.isNotEmpty()) {
                    val seqFormatted = String.format(Locale.US, "%03d", seqNum)
                    val learnerIdMatch = prefixMatches.firstOrNull { ex ->
                        val sec = ex.section.trim()
                        learners.any { l ->
                            l.gradeLevelCode == ex.gradeLevelCode &&
                                (sec.isBlank() || l.section.trim().equals(sec, ignoreCase = true)) &&
                                (l.learnerNumberId.trim().equals(seqFormatted, ignoreCase = true) ||
                                    l.learnerNumberId.trim() == seqNum.toString())
                        }
                    }
                    if (learnerIdMatch != null) return learnerIdMatch

                    val sizeMatch = prefixMatches.firstOrNull { ex ->
                        val sec = ex.section.trim()
                        learners.count { l ->
                            l.gradeLevelCode == ex.gradeLevelCode &&
                                (sec.isBlank() || l.section.trim().equals(sec, ignoreCase = true))
                        } >= seqNum
                    }
                    if (sizeMatch != null) return sizeMatch
                }
                return prefixMatches.first()
            }
        }

        if (isKey && byId == null) {
            return null
        }

        return byId
    }

    fun detectExamMismatch(
        expectedExam: ExamEntity?,
        qrPayload: ParsedQrPayload?,
        detectedExam: ExamEntity?
    ): ExamMismatchWarning? {
        if (expectedExam == null || qrPayload == null) return null
        val isKey = qrPayload.sheetCode.equals(ANSWER_KEY_CODE, ignoreCase = true)

        if (detectedExam != null && detectedExam.id != expectedExam.id) {
            val expectedGrade = GradeLevel.fromCode(expectedExam.gradeLevelCode).displayName
            val detectedGrade = GradeLevel.fromCode(detectedExam.gradeLevelCode).displayName
            return ExamMismatchWarning(
                expectedExam = expectedExam,
                detectedExam = detectedExam,
                scannedSheetCode = qrPayload.sheetCode,
                reason = "You selected ${expectedExam.subjectName} ($expectedGrade • ${expectedExam.termLabel} ${expectedExam.examTypeCode}), " +
                    "but scanned ${detectedExam.subjectName} ($detectedGrade • ${detectedExam.termLabel} ${detectedExam.examTypeCode} • Code: ${qrPayload.sheetCode})."
            )
        }

        val expectedPrefix = examSheetPrefix(expectedExam)
        val scannedPrefix = qrPayload.sheetCode.trim().substringBeforeLast("_", "")
        val prefixMatches = !isKey &&
            scannedPrefix.isNotBlank() &&
            scannedPrefix.equals(expectedPrefix, ignoreCase = true)
        val prefixMismatch = !isKey &&
            scannedPrefix.isNotBlank() &&
            !prefixMatches

        if (prefixMismatch || (qrPayload.examId != expectedExam.id && !prefixMatches)) {
            val expectedGrade = GradeLevel.fromCode(expectedExam.gradeLevelCode).displayName
            return ExamMismatchWarning(
                expectedExam = expectedExam,
                detectedExam = detectedExam,
                scannedSheetCode = qrPayload.sheetCode,
                reason = "You selected ${expectedExam.subjectName} ($expectedGrade • ${expectedPrefix}_NNN), " +
                    "but scanned a different paper (${qrPayload.sheetCode})."
            )
        }
        return null
    }
}
