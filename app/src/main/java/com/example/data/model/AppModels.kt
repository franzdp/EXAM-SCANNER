package com.example.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class ExamType(val code: String, val displayName: String) {
    ST1("ST1", "Summative Test 1"),
    ST2("ST2", "Summative Test 2"),
    TE("TE", "Term Examination");

    companion object {
        fun fromCode(code: String): ExamType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ST1
    }
}

@Serializable
enum class GradeLevel(val code: String, val displayName: String, val sortOrder: Int) {
    KINDER("K", "Kindergarten", 0),
    GRADE_1("1", "Grade 1", 1),
    GRADE_2("2", "Grade 2", 2),
    GRADE_3("3", "Grade 3", 3),
    GRADE_4("4", "Grade 4", 4),
    GRADE_5("5", "Grade 5", 5),
    GRADE_6("6", "Grade 6", 6);

    companion object {
        fun fromCode(code: String): GradeLevel =
            entries.firstOrNull {
                it.code.equals(code.trim(), ignoreCase = true) ||
                    it.displayName.equals(code.trim(), ignoreCase = true)
            } ?: GRADE_1

        fun fromInput(raw: String): GradeLevel {
            val cleaned = raw.trim().lowercase()
            return when {
                cleaned.startsWith("k") -> KINDER
                cleaned.contains("1") -> GRADE_1
                cleaned.contains("2") -> GRADE_2
                cleaned.contains("3") -> GRADE_3
                cleaned.contains("4") -> GRADE_4
                cleaned.contains("5") -> GRADE_5
                cleaned.contains("6") -> GRADE_6
                else -> GRADE_1
            }
        }
    }
}

@Serializable
enum class QuestionType {
    MCQ,
    TRUE_FALSE
}

@Serializable
enum class ScanSensitivity(
    val displayName: String,
    val description: String,
    val lightThreshold: Float,
    val solidThreshold: Float,
    val ambiguityDelta: Float
) {
    HIGH(
        displayName = "High Sensitivity",
        description = "Detects lighter pencil shading; flags faint marks more often.",
        lightThreshold = 0.17f,
        solidThreshold = 0.34f,
        ambiguityDelta = 0.12f
    ),
    BALANCED(
        displayName = "Balanced (Recommended)",
        description = "Optimized for standard #2 pencil and black/blue pen on A4.",
        lightThreshold = 0.22f,
        solidThreshold = 0.42f,
        ambiguityDelta = 0.14f
    ),
    STRICT(
        displayName = "Strict",
        description = "Requires dark solid shading; ignores faint smudge marks.",
        lightThreshold = 0.28f,
        solidThreshold = 0.50f,
        ambiguityDelta = 0.16f
    )
}

@Serializable
enum class SheetLayoutType(val displayName: String, val description: String) {
    STANDARD("Standard A4 Grid", "Balanced spacing for up to 100 items on A4."),
    LARGE_PRINT("Large Print (K–Grade 3)", "Extra-large bubbles and wider spacing for younger learners.")
}

@Serializable
enum class ScanMode(val displayName: String) {
    INDIVIDUAL("Individual Scan"),
    BATCH("Batch Scan"),
    ANSWER_KEY("Scan AS_KEY")
}

@Serializable
enum class ReviewReason(val label: String) {
    NONE("Clear"),
    LIGHT_SHADING("Lightly shaded"),
    MULTIPLE_MARKS("Multiple marks"),
    UNCLEAR_MARK("Unclear / erased")
}

@Serializable
enum class ItemCheckStatus {
    CORRECT,
    INCORRECT,
    UNANSWERED,
    NEEDS_REVIEW
}

@Serializable
data class SubjectConfig(
    val name: String,
    val code: String
)

@Serializable
data class ClassSectionConfig(
    val gradeLevelCode: String,
    val sectionName: String
)

@Serializable
data class ClassRecordGroup(
    val gradeLevelCode: String,
    val sectionName: String
)

object DefaultSubjects {
    val list = listOf(
        SubjectConfig("English", "ENG"),
        SubjectConfig("Mathematics", "MAT"),
        SubjectConfig("Science", "SCI"),
        SubjectConfig("Filipino", "FIL"),
        SubjectConfig("Araling Panlipunan", "AP"),
        SubjectConfig("MAPEH", "MAP"),
        SubjectConfig("EPP/TLE", "EPP")
    )
}

@Serializable
data class AppSettings(
    val schoolName: String = "BAGACAY ELEMENTARY SCHOOL",
    val schoolDistrict: String = "Department of Education",
    val schoolHead: String = "",
    val defaultTeacherName: String = "",
    val schoolLogoPath: String = "",
    val defaultGradeLevelCode: String = "5",
    val defaultMcqChoicesCount: Int = 4,
    val defaultLayoutType: SheetLayoutType = SheetLayoutType.STANDARD,
    val scanSensitivity: ScanSensitivity = ScanSensitivity.BALANCED,
    val passingThresholdPercent: Float = 75f,
    val customSubjects: List<SubjectConfig> = DefaultSubjects.list,
    val classSections: List<ClassSectionConfig> = emptyList()
)

@Serializable
data class DetectedItemAnswer(
    val itemNumber: Int,
    val questionType: QuestionType,
    val selectedAnswer: String?, // e.g., "A", "B", "T", "F", or null if blank
    val candidateAnswers: List<String> = emptyList(),
    val fillRatios: Map<String, Float> = emptyMap(),
    val reviewReason: ReviewReason = ReviewReason.NONE,
    val manuallyVerified: Boolean = false
)

@Serializable
data class ScoreBreakdown(
    val correctCount: Int,
    val incorrectCount: Int,
    val unansweredCount: Int,
    val needsReviewCount: Int,
    val totalItems: Int,
    val percentage: Float
)

@Serializable
data class ItemComparison(
    val itemNumber: Int,
    val questionType: QuestionType,
    val learnerAnswer: String?,
    val correctAnswer: String?,
    val status: ItemCheckStatus,
    val reviewReason: ReviewReason
)

@Serializable
enum class ItemDifficultyLevel(val label: String) {
    MASTERED("Mastered (75%+)"),
    MODERATE("Moderate (50–74%)"),
    NEEDS_RETEACHING("Needs Reteaching (<50%)"),
    NO_DATA("Pending Scans")
}

@Serializable
data class ItemAnalysisStat(
    val itemNumber: Int,
    val questionType: QuestionType,
    val correctAnswer: String,
    val correctCount: Int,
    val incorrectCount: Int,
    val unansweredCount: Int,
    val totalResponses: Int,
    val correctRatePercent: Float,
    val optionCounts: Map<String, Int> = emptyMap(),
    val mostCommonDistractor: String = "",
    val difficultyLevel: ItemDifficultyLevel = ItemDifficultyLevel.NO_DATA,
    val remarks: String = "Pending Scans"
)

@Serializable
data class ClassAnalyticsSummary(
    val completedCount: Int,
    val totalSheetsCount: Int,
    val unscannedCount: Int,
    val classAveragePercent: Float,
    val highestScore: Int,
    val lowestScore: Int,
    val passingCount: Int,
    val needsSupportCount: Int,
    val itemStats: List<ItemAnalysisStat>
)
