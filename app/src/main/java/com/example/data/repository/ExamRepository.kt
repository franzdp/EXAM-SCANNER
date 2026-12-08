package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.AnswerKeyEntity
import com.example.data.local.AnswerKeyVersionEntity
import com.example.data.local.AnswerSheetEntity
import com.example.data.local.AuditLogEntity
import com.example.data.local.BagacayDatabase
import com.example.data.local.ExamEntity
import com.example.data.local.LearnerEntity
import com.example.data.local.ScanResultEntity
import com.example.data.local.SettingsDataStore
import com.example.data.model.AppSettings
import com.example.data.model.ClassSectionConfig
import com.example.data.model.DetectedItemAnswer
import com.example.data.model.ExamType
import com.example.data.model.GradeLevel
import com.example.data.model.SheetLayoutType
import com.example.data.model.SubjectConfig
import com.example.domain.scoring.ScoringEngine
import com.example.domain.scoring.SheetCodeGenerator
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Serializable
data class FullBackupPayload(
    val formatVersion: Int = 2,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val settings: AppSettings,
    val teachers: List<String> = emptyList(),
    val gradeLevels: List<String> = GradeLevel.entries.map { "${it.code}:${it.displayName}" },
    val classSections: List<ClassSectionConfig> = emptyList(),
    val subjects: List<SubjectConfig> = emptyList(),
    val schoolLogoBase64: String = "",
    val exams: List<ExamEntity>,
    val learners: List<LearnerEntity>,
    val answerSheets: List<AnswerSheetEntity>,
    val answerKeys: List<AnswerKeyEntity>,
    val answerKeyVersions: List<AnswerKeyVersionEntity>,
    val scanResults: List<ScanResultEntity>,
    val auditLogs: List<AuditLogEntity>
)

sealed class SheetGenerationResult {
    data class Success(
        val learnerSheets: List<AnswerSheetEntity>,
        val answerKeySheet: AnswerSheetEntity
    ) : SheetGenerationResult()

    data class Error(val message: String) : SheetGenerationResult()
}

class ExamRepository(
    private val db: BagacayDatabase,
    private val settingsDataStore: SettingsDataStore
) {
    private val examDao = db.examDao()
    private val learnerDao = db.learnerDao()
    private val sheetDao = db.answerSheetDao()
    private val keyDao = db.answerKeyDao()
    private val scanDao = db.scanResultDao()
    private val auditDao = db.auditLogDao()

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    val settingsFlow: Flow<AppSettings> = settingsDataStore.settingsFlow
    val allExamsFlow: Flow<List<ExamEntity>> = examDao.observeAllExams()
    val allLearnersFlow: Flow<List<LearnerEntity>> = learnerDao.observeAllLearners()
    val allSheetsFlow: Flow<List<AnswerSheetEntity>> = sheetDao.observeAllSheets()
    val allKeysFlow: Flow<List<AnswerKeyEntity>> = keyDao.observeAllKeys()
    val allScanResultsFlow: Flow<List<ScanResultEntity>> = scanDao.observeAllScanResults()
    val recentLogsFlow: Flow<List<AuditLogEntity>> = auditDao.observeRecentLogs()

    fun observeExam(examId: Long): Flow<ExamEntity?> = examDao.observeExamById(examId)
    fun observeSheetsForExam(examId: Long): Flow<List<AnswerSheetEntity>> = sheetDao.observeSheetsForExam(examId)
    fun observeKeyForExam(examId: Long): Flow<AnswerKeyEntity?> = keyDao.observeKeyForExam(examId)
    fun observeKeyVersions(examId: Long): Flow<List<AnswerKeyVersionEntity>> = keyDao.observeVersionsForExam(examId)
    fun observeResultsForExam(examId: Long): Flow<List<ScanResultEntity>> = scanDao.observeResultsForExam(examId)
    fun observeLogsForExam(examId: Long): Flow<List<AuditLogEntity>> = auditDao.observeLogsForExam(examId)
    fun observeScanResultById(resultId: Long): Flow<ScanResultEntity?> = scanDao.observeResultById(resultId)

    suspend fun getCurrentSettings(): AppSettings = settingsDataStore.getCurrentSettings()
    suspend fun updateSettings(settings: AppSettings) = settingsDataStore.updateSettings(settings)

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
    ): Long {
        val total = mcqCount + tfCount
        val entity = ExamEntity(
            examUuid = UUID.randomUUID().toString(),
            schoolName = schoolName.trim(),
            teacherName = teacherName.trim(),
            subjectName = subjectName.trim(),
            subjectCode = subjectCode.trim().uppercase(Locale.US),
            gradeLevelCode = gradeLevel.code,
            section = section.trim(),
            termLabel = termLabel.trim(),
            examTypeCode = examType.code,
            mcqCount = mcqCount,
            mcqChoicesCount = mcqChoicesCount.coerceIn(3, 5),
            tfCount = tfCount,
            totalItems = total,
            layoutType = layoutType.name,
            examDateMillis = examDateMillis
        )
        val createdId = db.withTransaction {
            val id = examDao.insertExam(entity)
            auditDao.insertLog(
                AuditLogEntity(
                    examId = id,
                    eventType = "EXAM_CREATED",
                    summary = "Created ${entity.subjectName} (${gradeLevel.displayName} ${entity.termLabel} ${entity.examTypeCode})",
                    details = "Teacher: ${entity.teacherName.ifBlank { "—" }} • MCQ: $mcqCount ($mcqChoicesCount choices), T/F: $tfCount, Total: $total items"
                )
            )
            id
        }
        if (entity.section.isNotBlank()) {
            addClassSection(entity.gradeLevelCode, entity.section)
        }
        return createdId
    }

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
    ): ExamEntity? {
        val existing = examDao.getExamById(examId) ?: return null
        val total = mcqCount + tfCount
        val updated = existing.copy(
            schoolName = schoolName.trim(),
            teacherName = teacherName.trim(),
            subjectName = subjectName.trim(),
            subjectCode = subjectCode.trim().uppercase(Locale.US),
            gradeLevelCode = gradeLevel.code,
            section = section.trim(),
            termLabel = termLabel.trim(),
            examTypeCode = examType.code,
            mcqCount = mcqCount,
            mcqChoicesCount = mcqChoicesCount.coerceIn(3, 5),
            tfCount = tfCount,
            totalItems = total,
            layoutType = layoutType.name
        )
        db.withTransaction {
            examDao.updateExam(updated)
            auditDao.insertLog(
                AuditLogEntity(
                    examId = updated.id,
                    eventType = "EXAM_UPDATED",
                    summary = "Updated ${updated.subjectName} (${gradeLevel.displayName}${if (updated.section.isNotBlank()) " - ${updated.section}" else ""} ${updated.termLabel} ${updated.examTypeCode})",
                    details = "Teacher: ${updated.teacherName.ifBlank { "—" }} • MCQ: $mcqCount ($mcqChoicesCount choices), T/F: $tfCount, Total: $total items"
                )
            )
        }
        if (updated.section.isNotBlank()) {
            addClassSection(updated.gradeLevelCode, updated.section)
        }
        return updated
    }

    suspend fun updateExamTeacherName(examId: Long, teacherName: String): ExamEntity? {
        val existing = examDao.getExamById(examId) ?: return null
        val updated = existing.copy(teacherName = teacherName.trim())
        examDao.updateExam(updated)
        return updated
    }

    suspend fun deleteExam(examId: Long) {
        examDao.deleteExamById(examId)
    }

    suspend fun addClassSection(gradeLevelCode: String, sectionName: String) {
        val cleanSection = sectionName.trim()
        if (cleanSection.isBlank()) return
        val current = settingsDataStore.getCurrentSettings()
        val exists = current.classSections.any {
            it.gradeLevelCode == gradeLevelCode && it.sectionName.equals(cleanSection, ignoreCase = true)
        }
        if (!exists) {
            settingsDataStore.updateSettings(
                current.copy(
                    classSections = current.classSections + ClassSectionConfig(gradeLevelCode, cleanSection)
                )
            )
        }
    }

    suspend fun removeClassSection(gradeLevelCode: String, sectionName: String) {
        val cleanSection = sectionName.trim()
        val current = settingsDataStore.getCurrentSettings()
        val updated = current.classSections.filterNot {
            it.gradeLevelCode == gradeLevelCode && it.sectionName.equals(cleanSection, ignoreCase = true)
        }
        if (updated.size != current.classSections.size) {
            settingsDataStore.updateSettings(current.copy(classSections = updated))
        }
    }

    // Learner CRUD
    suspend fun addOrUpdateLearner(learner: LearnerEntity): Long {
        val id = if (learner.id == 0L) {
            learnerDao.insertLearner(learner)
        } else {
            val gradeLabel = GradeLevel.fromCode(learner.gradeLevelCode).displayName
            val gradeSection = if (learner.section.isNotBlank()) "$gradeLabel - ${learner.section.trim()}" else gradeLabel
            db.withTransaction {
                learnerDao.updateLearner(learner)
                sheetDao.syncLearnerSnapshot(learner.id, learner.fullName.trim(), gradeSection)
                scanDao.syncLearnerSnapshot(learner.id, learner.fullName.trim(), gradeSection)
            }
            learner.id
        }
        if (learner.section.isNotBlank()) {
            addClassSection(learner.gradeLevelCode, learner.section)
        }
        return id
    }

    suspend fun importLearners(learners: List<LearnerEntity>): Int {
        return importClassesAndLearners(emptyList(), learners).second
    }

    /**
     * Bulk creates classes (Grade Level + Section) and imports non-duplicate learners from CSV/Excel.
     * Returns Pair(newClassesCreated, newLearnersInserted).
     */
    suspend fun importClassesAndLearners(
        classes: List<ClassSectionConfig>,
        learners: List<LearnerEntity>
    ): Pair<Int, Int> {
        val currentSettings = settingsDataStore.getCurrentSettings()
        val existingSections = currentSettings.classSections.toMutableList()
        var newClassesCount = 0

        val allCandidateSections = (
            classes.map { it.gradeLevelCode to it.sectionName.trim() } +
                learners.mapNotNull { l -> l.section.trim().takeIf { it.isNotBlank() }?.let { l.gradeLevelCode to it } }
            ).filter { it.second.isNotBlank() }

        for ((gradeCode, secName) in allCandidateSections) {
            val alreadyExists = existingSections.any {
                it.gradeLevelCode == gradeCode && it.sectionName.equals(secName, ignoreCase = true)
            }
            if (!alreadyExists) {
                existingSections.add(ClassSectionConfig(gradeCode, secName))
                newClassesCount++
            }
        }
        if (newClassesCount > 0) {
            settingsDataStore.updateSettings(currentSettings.copy(classSections = existingSections))
        }

        val existing = learnerDao.getAllLearnersOnce()
        val existingKeys = existing.map {
            "${it.fullName.trim().lowercase(Locale.US)}|${it.gradeLevelCode}|${it.section.trim().lowercase(Locale.US)}"
        }.toMutableSet()

        val uniqueToInsert = learners.filter { candidate ->
            candidate.fullName.isNotBlank() && run {
                val key = "${candidate.fullName.trim().lowercase(Locale.US)}|${candidate.gradeLevelCode}|${candidate.section.trim().lowercase(Locale.US)}"
                existingKeys.add(key)
            }
        }
        if (uniqueToInsert.isNotEmpty()) {
            learnerDao.insertLearners(uniqueToInsert)
        }
        return newClassesCount to uniqueToInsert.size
    }

    suspend fun deleteLearner(learnerId: Long) {
        learnerDao.deleteLearnerById(learnerId)
    }

    /**
     * Imports rows from an editable Excel/CSV form, upserts learners into the roster,
     * and returns the resolved LearnerEntity list paired with any teacher-encoded sequence numbers.
     */
    suspend fun importLearnerFormEntries(
        entries: List<com.example.domain.export.ExcelWorkbookCodec.ParsedLearnerFormRow>
    ): Pair<List<LearnerEntity>, Map<Long, Int>> {
        if (entries.isEmpty()) return emptyList<LearnerEntity>() to emptyMap()
        val result = db.withTransaction {
            val allExisting = learnerDao.getAllLearnersOnce().toMutableList()
            val byKey = allExisting.associateBy {
                "${it.fullName.trim().lowercase(Locale.US)}|${it.gradeLevelCode}|${it.section.trim().lowercase(Locale.US)}"
            }.toMutableMap()

            val resolvedLearners = mutableListOf<LearnerEntity>()
            val preferredSeqByLearnerId = mutableMapOf<Long, Int>()

            for (entry in entries) {
                val cand = entry.learner
                val key = "${cand.fullName.trim().lowercase(Locale.US)}|${cand.gradeLevelCode}|${cand.section.trim().lowercase(Locale.US)}"
                val existing = byKey[key]
                val persisted = if (existing != null) {
                    if (cand.learnerNumberId.isNotBlank() && existing.learnerNumberId.isBlank()) {
                        val updated = existing.copy(learnerNumberId = cand.learnerNumberId)
                        learnerDao.updateLearner(updated)
                        byKey[key] = updated
                        updated
                    } else existing
                } else {
                    val newId = learnerDao.insertLearner(cand)
                    val inserted = cand.copy(id = newId)
                    byKey[key] = inserted
                    inserted
                }
                resolvedLearners.add(persisted)
                if (entry.sequenceNumber != null) {
                    preferredSeqByLearnerId[persisted.id] = entry.sequenceNumber
                }
            }
            resolvedLearners.distinctBy { it.id } to preferredSeqByLearnerId
        }
        result.first
            .mapNotNull { l -> l.section.trim().takeIf { it.isNotBlank() }?.let { l.gradeLevelCode to it } }
            .distinct()
            .forEach { (gCode, sec) -> addClassSection(gCode, sec) }
        return result
    }

    /**
     * Generates unique sequential answer sheets for selected learners OR numbered slots,
     * enforces 1 active code per learner per exam, prevents duplicates, and ensures AS_KEY exists.
     */
    suspend fun generateAnswerSheets(
        exam: ExamEntity,
        selectedLearners: List<LearnerEntity>,
        unassignedCount: Int,
        preferredSequenceByLearnerId: Map<Long, Int> = emptyMap()
    ): SheetGenerationResult {
        if (exam.schoolName.isBlank() || exam.subjectName.isBlank() || exam.totalItems <= 0) {
            return SheetGenerationResult.Error("Examination details are incomplete.")
        }
        if (selectedLearners.isEmpty() && unassignedCount <= 0) {
            return SheetGenerationResult.Error("Select at least one learner or enter a sheet count.")
        }

        return db.withTransaction {
            val existingSheets = sheetDao.getSheetsForExamOnce(exam.id)
            val existingCodes = existingSheets.map { it.sheetCode }.toMutableSet()
            val existingByLearnerId = existingSheets
                .filter { !it.isAnswerKeySheet && it.learnerId != null }
                .associateBy { it.learnerId!! }

            var nextSeq = (existingSheets.filter { !it.isAnswerKeySheet }.maxOfOrNull { it.sequenceNumber } ?: 0) + 1
            val gradeLevel = GradeLevel.fromCode(exam.gradeLevelCode)
            val examType = ExamType.fromCode(exam.examTypeCode)

            val newSheetsToInsert = mutableListOf<AnswerSheetEntity>()
            val activeLearnerSheets = mutableListOf<AnswerSheetEntity>()

            if (selectedLearners.isNotEmpty()) {
                for (learner in selectedLearners) {
                    val already = existingByLearnerId[learner.id]
                    if (already != null) {
                        // Rule 4: Each learner has only one active answer sheet code per examination.
                        val freshGradeSec = "${GradeLevel.fromCode(learner.gradeLevelCode).displayName}${if (learner.section.isNotBlank()) " - ${learner.section}" else ""}"
                        val synced = if (already.learnerNameSnapshot != learner.fullName || already.gradeSectionSnapshot != freshGradeSec) {
                            already.copy(
                                learnerNameSnapshot = learner.fullName,
                                gradeSectionSnapshot = freshGradeSec
                            ).also { sheetDao.upsertSheet(it) }
                        } else already
                        activeLearnerSheets.add(synced)
                    } else {
                        val preferred = preferredSequenceByLearnerId[learner.id]
                        var usedSeq = preferred ?: nextSeq
                        var candidateCode = SheetCodeGenerator.generateLearnerSheetCode(
                            subjectCode = exam.subjectCode,
                            gradeLevel = gradeLevel,
                            termLabel = exam.termLabel,
                            examType = examType,
                            learnerSequenceNumber = usedSeq
                        )
                        while (!existingCodes.add(candidateCode)) {
                            usedSeq = nextSeq
                            nextSeq++
                            candidateCode = SheetCodeGenerator.generateLearnerSheetCode(
                                subjectCode = exam.subjectCode,
                                gradeLevel = gradeLevel,
                                termLabel = exam.termLabel,
                                examType = examType,
                                learnerSequenceNumber = usedSeq
                            )
                        }
                        if (usedSeq >= nextSeq) nextSeq = usedSeq + 1

                        val sheet = AnswerSheetEntity(
                            examId = exam.id,
                            learnerId = learner.id,
                            learnerNameSnapshot = learner.fullName,
                            gradeSectionSnapshot = "${GradeLevel.fromCode(learner.gradeLevelCode).displayName}${if (learner.section.isNotBlank()) " - ${learner.section}" else ""}",
                            sequenceNumber = usedSeq,
                            sheetCode = candidateCode,
                            isAnswerKeySheet = false
                        )
                        newSheetsToInsert.add(sheet)
                        activeLearnerSheets.add(sheet)
                    }
                }
            } else {
                repeat(unassignedCount) {
                    var candidateCode: String
                    do {
                        candidateCode = SheetCodeGenerator.generateLearnerSheetCode(
                            subjectCode = exam.subjectCode,
                            gradeLevel = gradeLevel,
                            termLabel = exam.termLabel,
                            examType = examType,
                            learnerSequenceNumber = nextSeq
                        )
                        nextSeq++
                    } while (!existingCodes.add(candidateCode))

                    val seqNum = nextSeq - 1
                    val sheet = AnswerSheetEntity(
                        examId = exam.id,
                        learnerId = null,
                        learnerNameSnapshot = "Learner #$seqNum",
                        gradeSectionSnapshot = "${gradeLevel.displayName}${if (exam.section.isNotBlank()) " - ${exam.section}" else ""}",
                        sequenceNumber = seqNum,
                        sheetCode = candidateCode,
                        isAnswerKeySheet = false
                    )
                    newSheetsToInsert.add(sheet)
                    activeLearnerSheets.add(sheet)
                }
            }

            if (newSheetsToInsert.isNotEmpty()) {
                sheetDao.insertSheets(newSheetsToInsert)
            }

            // Ensure separate AS_KEY sheet exists
            var keySheet = existingSheets.firstOrNull { it.isAnswerKeySheet || it.sheetCode == SheetCodeGenerator.ANSWER_KEY_CODE }
            if (keySheet == null) {
                keySheet = AnswerSheetEntity(
                    examId = exam.id,
                    learnerId = null,
                    learnerNameSnapshot = "OFFICIAL ANSWER KEY",
                    gradeSectionSnapshot = gradeLevel.displayName,
                    sequenceNumber = 0,
                    sheetCode = SheetCodeGenerator.ANSWER_KEY_CODE,
                    isAnswerKeySheet = true
                )
                sheetDao.upsertSheet(keySheet)
            }

            auditDao.insertLog(
                AuditLogEntity(
                    examId = exam.id,
                    eventType = "SHEETS_GENERATED",
                    summary = "Generated ${activeLearnerSheets.size} learner sheets + AS_KEY",
                    details = "New sheets added: ${newSheetsToInsert.size}. Codes: ${activeLearnerSheets.firstOrNull()?.sheetCode ?: "-"} to ${activeLearnerSheets.lastOrNull()?.sheetCode ?: "-"}"
                )
            )

            // Re-fetch persisted IDs
            val persisted = sheetDao.getSheetsForExamOnce(exam.id)
            val finalLearners = activeLearnerSheets.mapNotNull { target ->
                persisted.firstOrNull { it.sheetCode == target.sheetCode }
            }
            val finalKey = persisted.first { it.isAnswerKeySheet || it.sheetCode == SheetCodeGenerator.ANSWER_KEY_CODE }
            SheetGenerationResult.Success(finalLearners, finalKey)
        }
    }

    suspend fun saveAnswerKey(
        exam: ExamEntity,
        answers: Map<Int, String>,
        source: String,
        revisionNote: String
    ): Int {
        val encoded = ScoringEngine.encodeKeyMap(answers)
        return db.withTransaction {
            val existing = keyDao.getKeyForExam(exam.id)
            val nextVersion = (existing?.currentVersion ?: 0) + 1
            val now = System.currentTimeMillis()

            keyDao.upsertKey(
                AnswerKeyEntity(
                    examId = exam.id,
                    answersJson = encoded,
                    currentVersion = nextVersion,
                    lastSource = source,
                    updatedAtMillis = now
                )
            )
            keyDao.insertVersion(
                AnswerKeyVersionEntity(
                    examId = exam.id,
                    versionNumber = nextVersion,
                    answersJson = encoded,
                    source = source,
                    revisionNote = revisionNote.ifBlank {
                        if (nextVersion == 1) "Initial answer key ($source)" else "Updated answer key ($source)"
                    },
                    createdAtMillis = now
                )
            )
            auditDao.insertLog(
                AuditLogEntity(
                    examId = exam.id,
                    sheetCode = SheetCodeGenerator.ANSWER_KEY_CODE,
                    eventType = if (nextVersion == 1) "KEY_SAVED" else "KEY_UPDATED",
                    summary = "Answer key v$nextVersion saved via $source",
                    details = revisionNote.ifBlank { "Configured ${answers.size}/${exam.totalItems} answers." },
                    timestampMillis = now
                )
            )
            nextVersion
        }
    }

    /**
     * Explicitly rescores previously scanned sheets when teacher confirms rescoring after an answer key update.
     * Preserves original score fields and records revision details in AuditLogEntity.
     */
    suspend fun rescoreExamResults(exam: ExamEntity): Int {
        return db.withTransaction {
            val key = keyDao.getKeyForExam(exam.id) ?: return@withTransaction 0
            val keyMap = ScoringEngine.decodeKeyMap(key.answersJson)
            val existingResults = scanDao.getResultsForExamOnce(exam.id)
            if (existingResults.isEmpty()) return@withTransaction 0

            val now = System.currentTimeMillis()
            val updated = existingResults.map { result ->
                val detected = ScoringEngine.decodeDetectedAnswers(result.detectedAnswersJson)
                val (breakdown, _) = ScoringEngine.evaluateSheet(detected, keyMap, exam.totalItems)
                result.copy(
                    correctCount = breakdown.correctCount,
                    incorrectCount = breakdown.incorrectCount,
                    unansweredCount = breakdown.unansweredCount,
                    needsReviewCount = breakdown.needsReviewCount,
                    percentage = breakdown.percentage,
                    keyVersionUsed = key.currentVersion,
                    lastUpdatedMillis = now
                )
            }
            scanDao.insertResults(updated)

            val dateStr = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.US).format(Date(now))
            auditDao.insertLog(
                AuditLogEntity(
                    examId = exam.id,
                    eventType = "RESCORED_FROM_KEY",
                    summary = "Rescored ${updated.size} sheets with Answer Key v${key.currentVersion}",
                    details = "Rescored on $dateStr. Original first-scan scores preserved in record metadata.",
                    timestampMillis = now
                )
            )
            updated.size
        }
    }

    suspend fun getExistingScanResult(examId: Long, sheetCode: String): ScanResultEntity? =
        scanDao.getResultBySheetCode(examId, sheetCode)

    suspend fun getExamById(examId: Long): ExamEntity? = examDao.getExamById(examId)
    suspend fun getKeyForExam(examId: Long): AnswerKeyEntity? = keyDao.getKeyForExam(examId)
    suspend fun getSheetByCode(examId: Long, sheetCode: String): AnswerSheetEntity? =
        sheetDao.getSheetByCode(examId, sheetCode)

    suspend fun saveScanResult(
        exam: ExamEntity,
        sheet: AnswerSheetEntity?,
        sheetCode: String,
        detectedAnswers: List<DetectedItemAnswer>,
        wasManuallyCorrected: Boolean,
        isRescanOverwrite: Boolean
    ): Long {
        val key = keyDao.getKeyForExam(exam.id)
            ?: throw IllegalStateException("Answer key must be completed before saving scan scores.")
        val keyMap = ScoringEngine.decodeKeyMap(key.answersJson)
        val (breakdown, _) = ScoringEngine.evaluateSheet(detectedAnswers, keyMap, exam.totalItems)
        val encodedDetected = ScoringEngine.encodeDetectedAnswers(detectedAnswers)
        val now = System.currentTimeMillis()

        return db.withTransaction {
            val allLearners = learnerDao.getAllLearnersOnce()
            val resolvedLearner = ScoringEngine.resolveSingleLearnerForScan(
                exam = exam,
                sheet = sheet,
                sheetCode = sheetCode,
                allLearners = allLearners
            )
            val resolvedLearnerId = resolvedLearner?.id ?: sheet?.learnerId
            val resolvedName = resolvedLearner?.fullName?.trim()
                ?: sheet?.learnerNameSnapshot?.takeIf { !it.startsWith("Learner #", ignoreCase = true) }
                ?: sheet?.learnerNameSnapshot
                ?: "Learner ($sheetCode)"
            val resolvedGradeSection = when {
                resolvedLearner != null -> buildString {
                    append(GradeLevel.fromCode(resolvedLearner.gradeLevelCode).displayName)
                    if (resolvedLearner.section.isNotBlank()) append(" - ${resolvedLearner.section.trim()}")
                }
                sheet != null -> sheet.gradeSectionSnapshot
                else -> buildString {
                    append(GradeLevel.fromCode(exam.gradeLevelCode).displayName)
                    if (exam.section.isNotBlank()) append(" - ${exam.section.trim()}")
                }
            }
            if (sheet != null && resolvedLearner != null &&
                (sheet.learnerId != resolvedLearner.id || sheet.learnerNameSnapshot != resolvedName)
            ) {
                sheetDao.upsertSheet(
                    sheet.copy(
                        learnerId = resolvedLearner.id,
                        learnerNameSnapshot = resolvedName,
                        gradeSectionSnapshot = resolvedGradeSection
                    )
                )
            }

            val previous = scanDao.getResultBySheetCode(exam.id, sheetCode)
            val entity = if (previous != null) {
                previous.copy(
                    sheetId = sheet?.id ?: previous.sheetId,
                    learnerId = resolvedLearnerId ?: previous.learnerId,
                    learnerName = if (sheet != null) resolvedName else previous.learnerName,
                    gradeSection = if (sheet != null) resolvedGradeSection else previous.gradeSection,
                    detectedAnswersJson = encodedDetected,
                    correctCount = breakdown.correctCount,
                    incorrectCount = breakdown.incorrectCount,
                    unansweredCount = breakdown.unansweredCount,
                    needsReviewCount = breakdown.needsReviewCount,
                    totalItems = exam.totalItems,
                    percentage = breakdown.percentage,
                    keyVersionUsed = key.currentVersion,
                    wasManuallyCorrected = wasManuallyCorrected || previous.wasManuallyCorrected,
                    lastUpdatedMillis = now
                )
            } else {
                ScanResultEntity(
                    examId = exam.id,
                    sheetId = sheet?.id,
                    sheetCode = sheetCode,
                    learnerId = resolvedLearnerId,
                    learnerName = resolvedName,
                    gradeSection = resolvedGradeSection,
                    detectedAnswersJson = encodedDetected,
                    correctCount = breakdown.correctCount,
                    incorrectCount = breakdown.incorrectCount,
                    unansweredCount = breakdown.unansweredCount,
                    needsReviewCount = breakdown.needsReviewCount,
                    totalItems = exam.totalItems,
                    percentage = breakdown.percentage,
                    keyVersionUsed = key.currentVersion,
                    originalCorrectCount = breakdown.correctCount,
                    originalPercentage = breakdown.percentage,
                    originalKeyVersion = key.currentVersion,
                    wasManuallyCorrected = wasManuallyCorrected,
                    scannedAtMillis = now,
                    lastUpdatedMillis = now
                )
            }

            val id = scanDao.upsertResult(entity)
            val eventType = when {
                isRescanOverwrite -> "SHEET_RESCANNED"
                wasManuallyCorrected -> "MANUAL_CORRECTION"
                else -> "SHEET_SCANNED"
            }
            auditDao.insertLog(
                AuditLogEntity(
                    examId = exam.id,
                    sheetCode = sheetCode,
                    eventType = eventType,
                    summary = "${entity.learnerName} ($sheetCode): ${breakdown.correctCount}/${exam.totalItems} (${ScoringEngine.formatPercent(breakdown.percentage)})",
                    details = buildString {
                        append("Correct: ${breakdown.correctCount}, Incorrect: ${breakdown.incorrectCount}, Blank: ${breakdown.unansweredCount}")
                        if (wasManuallyCorrected) append(" [Teacher verified/corrected]")
                        if (isRescanOverwrite && previous != null) {
                            append(" [Rescanned; previous: ${previous.correctCount}/${previous.totalItems}]")
                        }
                    },
                    timestampMillis = now
                )
            )
            id
        }
    }

    suspend fun exportFullBackupJson(schoolLogoBase64: String = ""): String {
        val currentSettings = settingsDataStore.getCurrentSettings()
        val allExams = examDao.getAllExamsOnce()
        val allLearners = learnerDao.getAllLearnersOnce()

        val allTeachers = (
            listOf(currentSettings.defaultTeacherName.trim()) +
                allExams.map { it.teacherName.trim() }
            )
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.US) }
            .sorted()

        val allSections = (
            currentSettings.classSections +
                allLearners.filter { it.section.isNotBlank() }.map {
                    ClassSectionConfig(it.gradeLevelCode, it.section.trim())
                } +
                allExams.filter { it.section.isNotBlank() }.map {
                    ClassSectionConfig(it.gradeLevelCode, it.section.trim())
                }
            )
            .distinctBy { "${it.gradeLevelCode}|${it.sectionName.trim().lowercase(Locale.US)}" }
            .sortedWith(
                compareBy<ClassSectionConfig> { GradeLevel.fromCode(it.gradeLevelCode).sortOrder }
                    .thenBy { it.sectionName.lowercase(Locale.US) }
            )

        val allSubjects = (
            currentSettings.customSubjects +
                allExams.filter { it.subjectName.isNotBlank() }.map {
                    SubjectConfig(it.subjectName.trim(), it.subjectCode.trim().uppercase(Locale.US))
                }
            )
            .distinctBy { it.name.trim().lowercase(Locale.US) }

        val payload = FullBackupPayload(
            formatVersion = 2,
            settings = currentSettings.copy(
                classSections = allSections,
                customSubjects = allSubjects
            ),
            teachers = allTeachers,
            gradeLevels = GradeLevel.entries.map { "${it.code}:${it.displayName}" },
            classSections = allSections,
            subjects = allSubjects,
            schoolLogoBase64 = schoolLogoBase64,
            exams = allExams,
            learners = allLearners,
            answerSheets = sheetDao.getAllSheetsOnce(),
            answerKeys = keyDao.getAllKeysOnce(),
            answerKeyVersions = keyDao.getAllVersionsOnce(),
            scanResults = scanDao.getAllScanResultsOnce(),
            auditLogs = auditDao.getAllLogsOnce()
        )
        return json.encodeToString(payload)
    }

    suspend fun restoreFromBackupJson(
        rawJson: String,
        restoredLogoPath: String? = null
    ): Result<FullBackupPayload> {
        return runCatching {
            val payload = json.decodeFromString<FullBackupPayload>(rawJson)
            db.withTransaction {
                examDao.deleteAllExams()
                learnerDao.deleteAllLearners()

                if (payload.learners.isNotEmpty()) learnerDao.insertLearners(payload.learners)
                payload.exams.forEach { examDao.insertExam(it) }
                if (payload.answerSheets.isNotEmpty()) sheetDao.insertSheets(payload.answerSheets)
                payload.answerKeys.forEach { keyDao.upsertKey(it) }
                if (payload.answerKeyVersions.isNotEmpty()) keyDao.insertVersions(payload.answerKeyVersions)
                if (payload.scanResults.isNotEmpty()) scanDao.insertResults(payload.scanResults)
                if (payload.auditLogs.isNotEmpty()) auditDao.insertLogs(payload.auditLogs)
            }
            val mergedSections = (
                payload.settings.classSections +
                    payload.classSections +
                    payload.learners.filter { it.section.isNotBlank() }.map {
                        ClassSectionConfig(it.gradeLevelCode, it.section.trim())
                    } +
                    payload.exams.filter { it.section.isNotBlank() }.map {
                        ClassSectionConfig(it.gradeLevelCode, it.section.trim())
                    }
                ).distinctBy { "${it.gradeLevelCode}|${it.sectionName.trim().lowercase(Locale.US)}" }

            val mergedSubjects = (payload.settings.customSubjects + payload.subjects)
                .distinctBy { it.name.trim().lowercase(Locale.US) }

            val mergedTeacher = payload.settings.defaultTeacherName.ifBlank {
                payload.teachers.firstOrNull().orEmpty()
            }

            settingsDataStore.updateSettings(
                payload.settings.copy(
                    defaultTeacherName = mergedTeacher,
                    schoolLogoPath = restoredLogoPath ?: payload.settings.schoolLogoPath,
                    classSections = mergedSections,
                    customSubjects = mergedSubjects
                )
            )
            payload
        }
    }

    suspend fun clearAllData() {
        db.withTransaction {
            examDao.deleteAllExams()
            learnerDao.deleteAllLearners()
        }
    }
}
