package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ExamDao {
    @Query("SELECT * FROM exams ORDER BY createdAtMillis DESC")
    fun observeAllExams(): Flow<List<ExamEntity>>

    @Query("SELECT * FROM exams ORDER BY createdAtMillis DESC")
    suspend fun getAllExamsOnce(): List<ExamEntity>

    @Query("SELECT * FROM exams WHERE id = :examId")
    fun observeExamById(examId: Long): Flow<ExamEntity?>

    @Query("SELECT * FROM exams WHERE id = :examId")
    suspend fun getExamById(examId: Long): ExamEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExam(exam: ExamEntity): Long

    @Update
    suspend fun updateExam(exam: ExamEntity)

    @Query("DELETE FROM exams WHERE id = :examId")
    suspend fun deleteExamById(examId: Long)

    @Query("DELETE FROM exams")
    suspend fun deleteAllExams()
}

@Dao
interface LearnerDao {
    @Query("SELECT * FROM learners ORDER BY gradeLevelCode ASC, section ASC, fullName ASC")
    fun observeAllLearners(): Flow<List<LearnerEntity>>

    @Query("SELECT * FROM learners ORDER BY gradeLevelCode ASC, section ASC, fullName ASC")
    suspend fun getAllLearnersOnce(): List<LearnerEntity>

    @Query("SELECT * FROM learners WHERE id = :learnerId")
    suspend fun getLearnerById(learnerId: Long): LearnerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLearner(learner: LearnerEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLearners(learners: List<LearnerEntity>): List<Long>

    @Update
    suspend fun updateLearner(learner: LearnerEntity)

    @Query("DELETE FROM learners WHERE id = :learnerId")
    suspend fun deleteLearnerById(learnerId: Long)

    @Query("DELETE FROM learners")
    suspend fun deleteAllLearners()
}

@Dao
interface AnswerSheetDao {
    @Query("SELECT * FROM answer_sheets WHERE examId = :examId ORDER BY isAnswerKeySheet ASC, sequenceNumber ASC")
    fun observeSheetsForExam(examId: Long): Flow<List<AnswerSheetEntity>>

    @Query("SELECT * FROM answer_sheets WHERE examId = :examId ORDER BY isAnswerKeySheet ASC, sequenceNumber ASC")
    suspend fun getSheetsForExamOnce(examId: Long): List<AnswerSheetEntity>

    @Query("SELECT * FROM answer_sheets ORDER BY examId DESC, isAnswerKeySheet ASC, sequenceNumber ASC")
    fun observeAllSheets(): Flow<List<AnswerSheetEntity>>

    @Query("SELECT * FROM answer_sheets")
    suspend fun getAllSheetsOnce(): List<AnswerSheetEntity>

    @Query("SELECT * FROM answer_sheets WHERE examId = :examId AND sheetCode = :sheetCode LIMIT 1")
    suspend fun getSheetByCode(examId: Long, sheetCode: String): AnswerSheetEntity?

    @Query("SELECT * FROM answer_sheets WHERE examId = :examId AND learnerId = :learnerId AND isAnswerKeySheet = 0 LIMIT 1")
    suspend fun getSheetForLearner(examId: Long, learnerId: Long): AnswerSheetEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSheets(sheets: List<AnswerSheetEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSheet(sheet: AnswerSheetEntity): Long

    @Query("DELETE FROM answer_sheets WHERE examId = :examId AND isAnswerKeySheet = 0")
    suspend fun deleteLearnerSheetsForExam(examId: Long)

    @Query("UPDATE answer_sheets SET learnerNameSnapshot = :fullName, gradeSectionSnapshot = :gradeSection WHERE learnerId = :learnerId AND isAnswerKeySheet = 0")
    suspend fun syncLearnerSnapshot(learnerId: Long, fullName: String, gradeSection: String)
}

@Dao
interface AnswerKeyDao {
    @Query("SELECT * FROM answer_keys")
    fun observeAllKeys(): Flow<List<AnswerKeyEntity>>

    @Query("SELECT * FROM answer_keys")
    suspend fun getAllKeysOnce(): List<AnswerKeyEntity>

    @Query("SELECT * FROM answer_keys WHERE examId = :examId LIMIT 1")
    fun observeKeyForExam(examId: Long): Flow<AnswerKeyEntity?>

    @Query("SELECT * FROM answer_keys WHERE examId = :examId LIMIT 1")
    suspend fun getKeyForExam(examId: Long): AnswerKeyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKey(key: AnswerKeyEntity)

    @Query("SELECT * FROM answer_key_versions WHERE examId = :examId ORDER BY versionNumber DESC")
    fun observeVersionsForExam(examId: Long): Flow<List<AnswerKeyVersionEntity>>

    @Query("SELECT * FROM answer_key_versions")
    suspend fun getAllVersionsOnce(): List<AnswerKeyVersionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVersion(version: AnswerKeyVersionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVersions(versions: List<AnswerKeyVersionEntity>)
}

@Dao
interface ScanResultDao {
    @Query("SELECT * FROM scan_results ORDER BY scannedAtMillis DESC")
    fun observeAllScanResults(): Flow<List<ScanResultEntity>>

    @Query("SELECT * FROM scan_results ORDER BY scannedAtMillis DESC")
    suspend fun getAllScanResultsOnce(): List<ScanResultEntity>

    @Query("SELECT * FROM scan_results WHERE examId = :examId ORDER BY sheetCode ASC")
    fun observeResultsForExam(examId: Long): Flow<List<ScanResultEntity>>

    @Query("SELECT * FROM scan_results WHERE examId = :examId ORDER BY sheetCode ASC")
    suspend fun getResultsForExamOnce(examId: Long): List<ScanResultEntity>

    @Query("SELECT * FROM scan_results WHERE id = :resultId LIMIT 1")
    fun observeResultById(resultId: Long): Flow<ScanResultEntity?>

    @Query("SELECT * FROM scan_results WHERE id = :resultId LIMIT 1")
    suspend fun getResultById(resultId: Long): ScanResultEntity?

    @Query("SELECT * FROM scan_results WHERE examId = :examId AND sheetCode = :sheetCode LIMIT 1")
    suspend fun getResultBySheetCode(examId: Long, sheetCode: String): ScanResultEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertResult(result: ScanResultEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResults(results: List<ScanResultEntity>)

    @Query("DELETE FROM scan_results WHERE id = :resultId")
    suspend fun deleteResultById(resultId: Long)

    @Query("UPDATE scan_results SET learnerName = :fullName, gradeSection = :gradeSection WHERE learnerId = :learnerId")
    suspend fun syncLearnerSnapshot(learnerId: Long, fullName: String, gradeSection: String)
}

@Dao
interface AuditLogDao {
    @Query("SELECT * FROM audit_logs ORDER BY timestampMillis DESC LIMIT 50")
    fun observeRecentLogs(): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs WHERE examId = :examId ORDER BY timestampMillis DESC")
    fun observeLogsForExam(examId: Long): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs ORDER BY timestampMillis DESC")
    suspend fun getAllLogsOnce(): List<AuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: AuditLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLogs(logs: List<AuditLogEntity>)
}
