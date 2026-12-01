package com.example.domain.scoring

import com.example.data.local.ExamEntity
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

    fun formatPercent(value: Float): String = String.format(Locale.US, "%.2f%%", value)
}
