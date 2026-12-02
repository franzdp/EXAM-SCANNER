package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AnswerKeyEntity
import com.example.data.local.AnswerKeyVersionEntity
import com.example.data.local.AnswerSheetEntity
import com.example.data.local.AuditLogEntity
import com.example.data.local.ExamEntity
import com.example.data.local.LearnerEntity
import com.example.data.local.ScanResultEntity
import com.example.data.model.AppSettings
import com.example.data.model.ClassRecordGroup
import com.example.data.model.DetectedItemAnswer
import com.example.data.model.ExamType
import com.example.data.model.GradeLevel
import com.example.data.model.SheetLayoutType
import com.example.data.repository.ExamRepository
import com.example.data.repository.FullBackupPayload
import com.example.data.repository.SheetGenerationResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.util.Locale

data class DashboardStats(
    val totalExams: Int = 0,
    val totalLearners: Int = 0,
    val totalScannedSheets: Int = 0,
    val totalCompletedExams: Int = 0,
    val totalClassRecords: Int = 0
)

class MainViewModel(val repository: ExamRepository) : ViewModel() {

    val settings: StateFlow<AppSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val exams: StateFlow<List<ExamEntity>> = repository.allExamsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val learners: StateFlow<List<LearnerEntity>> = repository.allLearnersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSheets: StateFlow<List<AnswerSheetEntity>> = repository.allSheetsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val answerKeys: StateFlow<List<AnswerKeyEntity>> = repository.allKeysFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scanResults: StateFlow<List<ScanResultEntity>> = repository.allScanResultsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentLogs: StateFlow<List<AuditLogEntity>> = repository.recentLogsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val classRecordGroups: StateFlow<List<ClassRecordGroup>> = combine(
        settings,
        learners,
        exams
    ) { currentSettings, learnerList, examList ->
        val seen = linkedMapOf<String, ClassRecordGroup>()
        fun addGroup(gradeCode: String, rawSection: String) {
            val sec = rawSection.trim()
            val key = "${gradeCode.uppercase(Locale.US)}|${sec.lowercase(Locale.US)}"
            if (!seen.containsKey(key)) {
                seen[key] = ClassRecordGroup(gradeCode, sec)
            }
        }
        currentSettings.classSections.forEach { addGroup(it.gradeLevelCode, it.sectionName) }
        learnerList.forEach { addGroup(it.gradeLevelCode, it.section) }
        examList.forEach { addGroup(it.gradeLevelCode, it.section) }
        seen.values.sortedWith(
            compareBy<ClassRecordGroup> { GradeLevel.fromCode(it.gradeLevelCode).sortOrder }
                .thenBy { it.sectionName.lowercase(Locale.US) }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dashboardStats: StateFlow<DashboardStats> = combine(
        exams,
        learners,
        scanResults,
        classRecordGroups
    ) { examList, learnerList, resultList, classGroups ->
        val completedExamIds = resultList.map { it.examId }.toSet()
        DashboardStats(
            totalExams = examList.size,
            totalLearners = learnerList.size,
            totalScannedSheets = resultList.size,
            totalCompletedExams = examList.count { completedExamIds.contains(it.id) },
            totalClassRecords = classGroups.size
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardStats())

    fun observeExam(examId: Long): Flow<ExamEntity?> = repository.observeExam(examId)
    fun observeSheets(examId: Long): Flow<List<AnswerSheetEntity>> = repository.observeSheetsForExam(examId)
    fun observeKey(examId: Long): Flow<AnswerKeyEntity?> = repository.observeKeyForExam(examId)
    fun observeKeyVersions(examId: Long): Flow<List<AnswerKeyVersionEntity>> = repository.observeKeyVersions(examId)
    fun observeResultsForExam(examId: Long): Flow<List<ScanResultEntity>> = repository.observeResultsForExam(examId)
    fun observeLogsForExam(examId: Long): Flow<List<AuditLogEntity>> = repository.observeLogsForExam(examId)
    fun observeScanResult(resultId: Long): Flow<ScanResultEntity?> = repository.observeScanResultById(resultId)

    suspend fun createExam(
        schoolName: String,
        teacherName: String,
        subjectName: String,
        subjectCode: String,
        gradeLevel: GradeLevel,
        section: String,
        termLabel: String,
        examType: ExamType,
        mcqCount: Int,
        mcqChoicesCount: Int,
        tfCount: Int,
        layoutType: SheetLayoutType,
        examDateMillis: Long
    ): Long = repository.createExam(
        schoolName = schoolName,
        teacherName = teacherName,
        subjectName = subjectName,
        subjectCode = subjectCode,
        gradeLevel = gradeLevel,
        section = section,
        termLabel = termLabel,
        examType = examType,
        mcqCount = mcqCount,
        mcqChoicesCount = mcqChoicesCount,
        tfCount = tfCount,
        layoutType = layoutType,
        examDateMillis = examDateMillis
    )

    suspend fun updateExam(
        examId: Long,
        schoolName: String,
        teacherName: String,
        subjectName: String,
        subjectCode: String,
        gradeLevel: GradeLevel,
        section: String,
        termLabel: String,
        examType: ExamType,
        mcqCount: Int,
        mcqChoicesCount: Int,
        tfCount: Int,
        layoutType: SheetLayoutType
    ): ExamEntity? = repository.updateExam(
        examId = examId,
        schoolName = schoolName,
        teacherName = teacherName,
        subjectName = subjectName,
        subjectCode = subjectCode,
        gradeLevel = gradeLevel,
        section = section,
        termLabel = termLabel,
        examType = examType,
        mcqCount = mcqCount,
        mcqChoicesCount = mcqChoicesCount,
        tfCount = tfCount,
        layoutType = layoutType
    )

    suspend fun updateExamTeacherName(examId: Long, teacherName: String): ExamEntity? =
        repository.updateExamTeacherName(examId, teacherName)

    suspend fun deleteExam(examId: Long) = repository.deleteExam(examId)

    suspend fun addClassSection(gradeLevelCode: String, sectionName: String) =
        repository.addClassSection(gradeLevelCode, sectionName)

    suspend fun removeClassSection(gradeLevelCode: String, sectionName: String) =
        repository.removeClassSection(gradeLevelCode, sectionName)

    suspend fun saveLearner(learner: LearnerEntity): Long = repository.addOrUpdateLearner(learner)

    suspend fun importLearners(learners: List<LearnerEntity>): Int = repository.importLearners(learners)

    suspend fun importClassesAndLearners(
        classes: List<com.example.data.model.ClassSectionConfig>,
        learners: List<LearnerEntity>
    ): Pair<Int, Int> = repository.importClassesAndLearners(classes, learners)

    suspend fun importLearnerFormEntries(
        entries: List<com.example.domain.export.ExcelWorkbookCodec.ParsedLearnerFormRow>
    ): Pair<List<LearnerEntity>, Map<Long, Int>> = repository.importLearnerFormEntries(entries)

    suspend fun deleteLearner(learnerId: Long) = repository.deleteLearner(learnerId)

    suspend fun generateSheets(
        exam: ExamEntity,
        selectedLearners: List<LearnerEntity>,
        unassignedCount: Int,
        preferredSequenceByLearnerId: Map<Long, Int> = emptyMap()
    ): SheetGenerationResult = repository.generateAnswerSheets(
        exam,
        selectedLearners,
        unassignedCount,
        preferredSequenceByLearnerId
    )

    suspend fun saveAnswerKey(
        exam: ExamEntity,
        answers: Map<Int, String>,
        source: String,
        revisionNote: String
    ): Int = repository.saveAnswerKey(exam, answers, source, revisionNote)

    suspend fun rescoreExam(exam: ExamEntity): Int = repository.rescoreExamResults(exam)

    suspend fun saveScanResult(
        exam: ExamEntity,
        sheet: AnswerSheetEntity?,
        sheetCode: String,
        detectedAnswers: List<DetectedItemAnswer>,
        wasManuallyCorrected: Boolean,
        isRescanOverwrite: Boolean
    ): Long = repository.saveScanResult(
        exam = exam,
        sheet = sheet,
        sheetCode = sheetCode,
        detectedAnswers = detectedAnswers,
        wasManuallyCorrected = wasManuallyCorrected,
        isRescanOverwrite = isRescanOverwrite
    )

    suspend fun updateSettings(newSettings: AppSettings) = repository.updateSettings(newSettings)

    suspend fun exportBackupJson(): String = repository.exportFullBackupJson()

    suspend fun restoreBackupJson(rawJson: String): Result<FullBackupPayload> =
        repository.restoreFromBackupJson(rawJson)

    suspend fun clearAllData() = repository.clearAllData()

    class Factory(private val repository: ExamRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository) as T
        }
    }
}
