package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "exams")
data class ExamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val examUuid: String,
    val schoolName: String,
    val teacherName: String = "",
    val subjectName: String,
    val subjectCode: String,
    val gradeLevelCode: String,
    val section: String = "",
    val termLabel: String,
    val examTypeCode: String,
    val mcqCount: Int,
    val mcqChoicesCount: Int = 4,
    val tfCount: Int,
    val totalItems: Int,
    val layoutType: String = "STANDARD",
    val examDateMillis: Long,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "learners")
data class LearnerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fullName: String,
    val gradeLevelCode: String,
    val section: String,
    val learnerNumberId: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "answer_sheets",
    foreignKeys = [
        ForeignKey(
            entity = ExamEntity::class,
            parentColumns = ["id"],
            childColumns = ["examId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["examId"]),
        Index(value = ["examId", "sheetCode"], unique = true)
    ]
)
data class AnswerSheetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val examId: Long,
    val learnerId: Long? = null,
    val learnerNameSnapshot: String,
    val gradeSectionSnapshot: String,
    val sequenceNumber: Int,
    val sheetCode: String,
    val isAnswerKeySheet: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "answer_keys",
    foreignKeys = [
        ForeignKey(
            entity = ExamEntity::class,
            parentColumns = ["id"],
            childColumns = ["examId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class AnswerKeyEntity(
    @PrimaryKey val examId: Long,
    val answersJson: String, // JSON map of itemNumber -> choice ("A".."E" or "T"/"F")
    val currentVersion: Int = 1,
    val lastSource: String = "Manual",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "answer_key_versions",
    foreignKeys = [
        ForeignKey(
            entity = ExamEntity::class,
            parentColumns = ["id"],
            childColumns = ["examId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["examId"])]
)
data class AnswerKeyVersionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val examId: Long,
    val versionNumber: Int,
    val answersJson: String,
    val source: String,
    val revisionNote: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "scan_results",
    foreignKeys = [
        ForeignKey(
            entity = ExamEntity::class,
            parentColumns = ["id"],
            childColumns = ["examId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["examId"]),
        Index(value = ["examId", "sheetCode"], unique = true)
    ]
)
data class ScanResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val examId: Long,
    val sheetId: Long? = null,
    val sheetCode: String,
    val learnerId: Long? = null,
    val learnerName: String,
    val gradeSection: String,
    val detectedAnswersJson: String, // JSON List<DetectedItemAnswer>
    val correctCount: Int,
    val incorrectCount: Int,
    val unansweredCount: Int,
    val needsReviewCount: Int,
    val totalItems: Int,
    val percentage: Float,
    val keyVersionUsed: Int,
    val originalCorrectCount: Int,
    val originalPercentage: Float,
    val originalKeyVersion: Int,
    val wasManuallyCorrected: Boolean = false,
    val scannedAtMillis: Long = System.currentTimeMillis(),
    val lastUpdatedMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "audit_logs",
    foreignKeys = [
        ForeignKey(
            entity = ExamEntity::class,
            parentColumns = ["id"],
            childColumns = ["examId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["examId"])]
)
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val examId: Long,
    val sheetCode: String? = null,
    val eventType: String,
    val summary: String,
    val details: String,
    val timestampMillis: Long = System.currentTimeMillis()
)
