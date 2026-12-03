package com.example.domain.scoring

import com.example.data.local.AnswerSheetEntity
import com.example.data.local.ExamEntity
import com.example.data.local.LearnerEntity
import com.example.data.local.ScanResultEntity
import com.example.data.model.ClassAnalyticsSummary
import com.example.data.model.DetectedItemAnswer
import com.example.data.model.ItemAnalysisStat
import com.example.data.model.ItemCheckStatus
import com.example.data.model.ItemComparison
import com.example.data.model.ItemDifficultyLevel
import com.example.data.model.QuestionType
import com.example.data.model.ReviewReason
import com.example.data.model.ScoreBreakdown
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

object ScoringEngine {

    private val json = Json { ignoreUnknownKeys = true }

    fun encodeKeyMap(answers: Map<Int, String>): String =
        json.encodeToString(answers.entries.associate { it.key.toString() to it.value })

    fun decodeKeyMap(raw: String): Map<Int, String> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, String>>(raw)
                .mapNotNull { (k, v) -> k.toIntOrNull()?.let { it to v } }
                .toMap()
        }.getOrDefault(emptyMap())
    }

    fun encodeDetectedAnswers(list: List<DetectedItemAnswer>): String =
        json.encodeToString(list)

    fun decodeDetectedAnswers(raw: String): List<DetectedItemAnswer> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<DetectedItemAnswer>>(raw)
        }.getOrDefault(emptyList())
    }

    fun evaluateSheet(
        detectedAnswers: List<DetectedItemAnswer>,
        answerKey: Map<Int, String>,
        totalItems: Int
    ): Pair<ScoreBreakdown, List<ItemComparison>> {
        val byItem = detectedAnswers.associateBy { it.itemNumber }
        var correct = 0
        var incorrect = 0
        var unanswered = 0
        var needsReview = 0

        val comparisons = (1..totalItems).map { itemNo ->
            val det = byItem[itemNo]
            val key = answerKey[itemNo]?.trim()?.uppercase(Locale.US)
            val learnerAns = det?.selectedAnswer?.trim()?.uppercase(Locale.US)
            val unresolvedReview = det != null &&
                det.reviewReason != ReviewReason.NONE &&
                !det.manuallyVerified

            val status = when {
                unresolvedReview -> {
                    needsReview++
                    ItemCheckStatus.NEEDS_REVIEW
                }
                learnerAns.isNullOrEmpty() -> {
                    unanswered++
                    ItemCheckStatus.UNANSWERED
                }
                key != null && learnerAns == key -> {
                    correct++
                    ItemCheckStatus.CORRECT
                }
                else -> {
                    incorrect++
                    ItemCheckStatus.INCORRECT
                }
            }

            ItemComparison(
                itemNumber = itemNo,
                questionType = det?.questionType ?: QuestionType.MCQ,
                learnerAnswer = learnerAns,
                correctAnswer = key,
                status = status,
                reviewReason = det?.reviewReason ?: ReviewReason.NONE
            )
        }

        val percentage = if (totalItems > 0) {
            (correct.toFloat() / totalItems.toFloat()) * 100f
        } else 0f

        return ScoreBreakdown(
            correctCount = correct,
            incorrectCount = incorrect,
            unansweredCount = unanswered,
            needsReviewCount = needsReview,
            totalItems = totalItems,
            percentage = percentage
        ) to comparisons
    }

    fun computeClassAnalytics(
        exam: ExamEntity,
        answerKey: Map<Int, String>,
        results: List<ScanResultEntity>,
        totalAssignedSheets: Int,
        passingThresholdPercent: Float
    ): ClassAnalyticsSummary {
        val completedCount = results.size
        val unscannedCount = (totalAssignedSheets - completedCount).coerceAtLeast(0)
        val avg = if (completedCount > 0) {
            results.map { it.percentage }.average().toFloat()
        } else 0f
        val highest = results.maxOfOrNull { it.correctCount } ?: 0
        val lowest = results.minOfOrNull { it.correctCount } ?: 0
        val passing = results.count { it.percentage >= passingThresholdPercent }
        val needsSupport = (completedCount - passing).coerceAtLeast(0)

        val decodedByResult = results.map { decodeDetectedAnswers(it.detectedAnswersJson).associateBy { d -> d.itemNumber } }

        val mcqLabels = listOf("A", "B", "C", "D", "E").take(exam.mcqChoicesCount.coerceIn(3, 5))
        val tfLabels = listOf("T", "F")

        val itemStats = (1..exam.totalItems).map { itemNo ->
            val qType = if (itemNo <= exam.mcqCount) QuestionType.MCQ else QuestionType.TRUE_FALSE
            val expected = answerKey[itemNo]?.trim()?.uppercase(Locale.US).orEmpty()
            var cCount = 0
            var iCount = 0
            var uCount = 0
            val countsMap = linkedMapOf<String, Int>()
            (if (qType == QuestionType.MCQ) mcqLabels else tfLabels).forEach { countsMap[it] = 0 }

            decodedByResult.forEach { map ->
                val ans = map[itemNo]?.selectedAnswer?.trim()?.uppercase(Locale.US)
                if (!ans.isNullOrEmpty()) {
                    countsMap[ans] = (countsMap[ans] ?: 0) + 1
                }
                when {
                    ans.isNullOrEmpty() -> uCount++
                    expected.isNotEmpty() && ans == expected -> cCount++
                    else -> iCount++
                }
            }

            val rate = if (completedCount > 0) (cCount.toFloat() / completedCount.toFloat()) * 100f else 0f
            val distractorEntry = countsMap.entries
                .filter { (choice, count) -> count > 0 && choice != expected }
                .maxByOrNull { it.value }
            val commonDistractor = if (distractorEntry != null) {
                "${distractorEntry.key} (${distractorEntry.value})"
            } else "—"

            val difficulty = when {
                completedCount == 0 -> ItemDifficultyLevel.NO_DATA
                rate >= 75f -> ItemDifficultyLevel.MASTERED
                rate >= 50f -> ItemDifficultyLevel.MODERATE
                else -> ItemDifficultyLevel.NEEDS_RETEACHING
            }
            val remarks = when (difficulty) {
                ItemDifficultyLevel.MASTERED -> "Mastered"
                ItemDifficultyLevel.MODERATE -> "Moderate"
                ItemDifficultyLevel.NEEDS_RETEACHING -> "Needs Reteaching"
                ItemDifficultyLevel.NO_DATA -> "Pending Scans"
            }

            ItemAnalysisStat(
                itemNumber = itemNo,
                questionType = qType,
                correctAnswer = expected,
                correctCount = cCount,
                incorrectCount = iCount,
                unansweredCount = uCount,
                totalResponses = completedCount,
                correctRatePercent = rate,
                optionCounts = countsMap.toMap(),
                mostCommonDistractor = commonDistractor,
                difficultyLevel = difficulty,
                remarks = remarks
            )
        }

        return ClassAnalyticsSummary(
            completedCount = completedCount,
            totalSheetsCount = totalAssignedSheets,
            unscannedCount = unscannedCount,
            classAveragePercent = avg,
            highestScore = highest,
            lowestScore = lowest,
            passingCount = passing,
            needsSupportCount = needsSupport,
            itemStats = itemStats
        )
    }

    private fun normalizePersonName(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").lowercase(Locale.US)

    private fun extractSectionFromGradeSection(gradeSection: String): String {
        val idx = gradeSection.indexOf(" - ")
        return if (idx >= 0) gradeSection.substring(idx + 3).trim() else ""
    }

    private fun extractSequenceFromSheetCode(sheetCode: String): Int? {
        val tail = sheetCode.trim().substringAfterLast("_", "")
        if (tail.isEmpty() || !tail.all { it.isDigit() }) return null
        return tail.toIntOrNull()?.takeIf { it > 0 }
    }

    fun resolveSingleLearnerForScan(
        exam: ExamEntity,
        sheet: AnswerSheetEntity?,
        sheetCode: String,
        allLearners: List<LearnerEntity>
    ): LearnerEntity? {
        if (allLearners.isEmpty()) return null
        val learnersById = allLearners.associateBy { it.id }

        // 1. Direct active learnerId on the AnswerSheetEntity
        sheet?.learnerId?.let { id ->
            learnersById[id]?.let { return it }
        }

        val examSection = exam.section.trim()
        val gradeLearners = allLearners.filter { it.gradeLevelCode == exam.gradeLevelCode }

        // 2. Snapshot name match (ignoring case & extra whitespace)
        val snapName = sheet?.learnerNameSnapshot?.trim().orEmpty()
        if (snapName.isNotBlank() &&
            !snapName.startsWith("Learner #", ignoreCase = true) &&
            !snapName.equals("OFFICIAL ANSWER KEY", ignoreCase = true)
        ) {
            val normSnap = normalizePersonName(snapName)
            val sectionMatch = if (examSection.isNotBlank()) {
                gradeLearners.firstOrNull {
                    it.section.trim().equals(examSection, ignoreCase = true) &&
                        normalizePersonName(it.fullName) == normSnap
                }
            } else null
            if (sectionMatch != null) return sectionMatch

            gradeLearners.firstOrNull { normalizePersonName(it.fullName) == normSnap }?.let { return it }
            allLearners.firstOrNull { normalizePersonName(it.fullName) == normSnap }?.let { return it }
        }

        // 3. Sequence number (#001, #002...) fallback for numbered sheets or re-imported rosters
        val seqNum = sheet?.sequenceNumber?.takeIf { it > 0 } ?: extractSequenceFromSheetCode(sheetCode)
        if (seqNum != null) {
            val targetSection = examSection.ifBlank {
                sheet?.gradeSectionSnapshot?.let { extractSectionFromGradeSection(it) }.orEmpty()
            }
            val candidatePool = when {
                targetSection.isNotBlank() -> gradeLearners.filter {
                    it.section.trim().equals(targetSection, ignoreCase = true)
                }
                gradeLearners.map { it.section.trim().lowercase(Locale.US) }.distinct().size <= 1 -> gradeLearners
                else -> emptyList()
            }.sortedWith(compareBy<LearnerEntity> { it.section.trim().lowercase(Locale.US) }.thenBy { it.id })

            if (candidatePool.isNotEmpty()) {
                val formattedSeq = String.format(Locale.US, "%03d", seqNum)
                val byNumberId = candidatePool.firstOrNull {
                    val nid = it.learnerNumberId.trim()
                    nid.equals(formattedSeq, ignoreCase = true) || nid == seqNum.toString()
                }
                if (byNumberId != null) return byNumberId
                candidatePool.getOrNull(seqNum - 1)?.let { return it }
            } else {
                val formattedSeq = String.format(Locale.US, "%03d", seqNum)
                val exactIdMatches = gradeLearners.filter {
                    val nid = it.learnerNumberId.trim()
                    nid.equals(formattedSeq, ignoreCase = true) || nid == seqNum.toString()
                }
                if (exactIdMatches.size == 1) return exactIdMatches.first()
            }
        }
        return null
    }

    /**
     * Resolves (examId, learnerId) -> ScanResultEntity for Class Records UI & Excel export.
     * Supports direct learnerId links, AnswerSheetEntity links, normalized name matching,
     * and #001 class sequence number matching so scores always appear under their subject.
     */
    fun resolveLearnerScanMap(
        learners: List<LearnerEntity>,
        exams: List<ExamEntity>,
        results: List<ScanResultEntity>,
        sheets: List<AnswerSheetEntity> = emptyList()
    ): Map<Pair<Long, Long>, ScanResultEntity> {
        if (learners.isEmpty() || exams.isEmpty() || results.isEmpty()) return emptyMap()

        val learnerIds = learners.map { it.id }.toSet()
        val examsById = exams.associateBy { it.id }
        val sheetsByExamAndCode = sheets.associateBy { it.examId to it.sheetCode }
        val resolved = linkedMapOf<Pair<Long, Long>, ScanResultEntity>()
        val assignedResultIds = HashSet<Long>(results.size)

        // Pass 1: Direct learnerId match on ScanResultEntity
        for (res in results) {
            val lid = res.learnerId
            if (lid != null && lid in learnerIds && examsById.containsKey(res.examId)) {
                val key = res.examId to lid
                if (!resolved.containsKey(key)) {
                    resolved[key] = res
                    assignedResultIds.add(res.id)
                }
            }
        }

        // Pass 2: Link via AnswerSheetEntity or normalized learnerName
        for (res in results) {
            if (res.id in assignedResultIds) continue
            val exam = examsById[res.examId] ?: continue
            val sheet = sheetsByExamAndCode[res.examId to res.sheetCode]
            val gradeLearners = learners.filter { it.gradeLevelCode == exam.gradeLevelCode }

            var matchedLearner: LearnerEntity? = null
            if (sheet?.learnerId != null && sheet.learnerId in learnerIds) {
                matchedLearner = learners.firstOrNull { it.id == sheet.learnerId }
            }
            if (matchedLearner == null) {
                val candidateName = res.learnerName.trim().takeUnless {
                    it.isBlank() ||
                        it.startsWith("Learner #", ignoreCase = true) ||
                        it.startsWith("Learner (", ignoreCase = true)
                } ?: sheet?.learnerNameSnapshot?.trim()?.takeUnless {
                    it.isBlank() || it.startsWith("Learner #", ignoreCase = true)
                }
                if (!candidateName.isNullOrBlank()) {
                    val norm = normalizePersonName(candidateName)
                    val sec = exam.section.trim()
                    matchedLearner = (if (sec.isNotBlank()) {
                        gradeLearners.firstOrNull {
                            it.section.trim().equals(sec, ignoreCase = true) &&
                                normalizePersonName(it.fullName) == norm
                        }
                    } else null) ?: gradeLearners.firstOrNull { normalizePersonName(it.fullName) == norm }
                }
            }
            if (matchedLearner != null) {
                val key = res.examId to matchedLearner.id
                if (!resolved.containsKey(key)) {
                    resolved[key] = res
                    assignedResultIds.add(res.id)
                }
            }
        }

        // Pass 3: Fallback via sequence number (#001, #002...) in sheetCode or AnswerSheetEntity
        for (res in results) {
            if (res.id in assignedResultIds) continue
            val exam = examsById[res.examId] ?: continue
            val sheet = sheetsByExamAndCode[res.examId to res.sheetCode]
            val seqNum = sheet?.sequenceNumber?.takeIf { it > 0 }
                ?: extractSequenceFromSheetCode(res.sheetCode)
                ?: continue

            val gradeLearners = learners.filter { it.gradeLevelCode == exam.gradeLevelCode }
            val targetSection = exam.section.trim()
                .ifBlank { extractSectionFromGradeSection(res.gradeSection) }
                .ifBlank { sheet?.gradeSectionSnapshot?.let { extractSectionFromGradeSection(it) }.orEmpty() }

            val candidatePool = when {
                targetSection.isNotBlank() -> gradeLearners.filter {
                    it.section.trim().equals(targetSection, ignoreCase = true)
                }
                gradeLearners.map { it.section.trim().lowercase(Locale.US) }.distinct().size <= 1 -> gradeLearners
                else -> emptyList()
            }.sortedWith(compareBy<LearnerEntity> { it.section.trim().lowercase(Locale.US) }.thenBy { it.id })

            if (candidatePool.isNotEmpty()) {
                val formattedSeq = String.format(Locale.US, "%03d", seqNum)
                val seqLearner = candidatePool.firstOrNull {
                    val nid = it.learnerNumberId.trim()
                    nid.equals(formattedSeq, ignoreCase = true) || nid == seqNum.toString()
                } ?: candidatePool.getOrNull(seqNum - 1)

                if (seqLearner != null) {
                    val key = res.examId to seqLearner.id
                    if (!resolved.containsKey(key)) {
                        resolved[key] = res
                        assignedResultIds.add(res.id)
                    }
                }
            }
        }

        return resolved
    }

    fun formatPercent(value: Float): String = String.format(Locale.US, "%.2f%%", value)
}
