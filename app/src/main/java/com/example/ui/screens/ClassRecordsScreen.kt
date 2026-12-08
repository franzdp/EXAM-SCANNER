package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ExamEntity
import com.example.data.local.LearnerEntity
import com.example.data.local.ScanResultEntity
import com.example.data.model.GradeLevel
import com.example.domain.export.ExcelWorkbookCodec
import com.example.domain.export.PdfReportGenerator
import com.example.domain.export.ShareAndPrintHelper
import com.example.domain.scoring.ScoringEngine
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SchoolTopBar
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.SchoolGreen
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.RecordsSubTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@Composable
fun ClassRecordsScreen(
    viewModel: MainViewModel,
    initialGradeCode: String = "",
    initialSection: String = "",
    initialExamId: Long = -1L,
    onBack: () -> Unit,
    onOpenResult: (Long) -> Unit,
    onOpenLearners: () -> Unit,
    onOpenExaminations: () -> Unit
) {
    val activeSubTab by viewModel.recordsSubTab.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            SchoolTopBar(
                title = "Class Records",
                subtitle = "Gradebooks & subject scores",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            ClassRecordsPane(
                viewModel = viewModel,
                activeSubTab = activeSubTab,
                onSelectSubTab = { viewModel.selectRecordsSubTab(it) },
                initialGradeCode = initialGradeCode,
                initialSection = initialSection,
                initialExamId = initialExamId,
                onOpenResult = onOpenResult,
                onOpenLearners = onOpenLearners,
                onOpenExaminations = onOpenExaminations
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClassRecordsPane(
    viewModel: MainViewModel,
    activeSubTab: RecordsSubTab,
    onSelectSubTab: (RecordsSubTab) -> Unit,
    initialGradeCode: String = "",
    initialSection: String = "",
    initialExamId: Long = -1L,
    onOpenResult: (Long) -> Unit,
    onOpenLearners: () -> Unit,
    onOpenExaminations: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val learners by viewModel.learners.collectAsStateWithLifecycle()
    val exams by viewModel.exams.collectAsStateWithLifecycle()
    val scanResults by viewModel.scanResults.collectAsStateWithLifecycle()
    val allSheets by viewModel.allSheets.collectAsStateWithLifecycle()
    val classGroups by viewModel.classRecordGroups.collectAsStateWithLifecycle()

    var selectedGrade by remember {
        mutableStateOf(
            if (initialGradeCode.isNotBlank()) GradeLevel.fromCode(initialGradeCode)
            else GradeLevel.fromCode(settings.defaultGradeLevelCode)
        )
    }
    var selectedSection by remember { mutableStateOf(initialSection.ifBlank { "All" }) }
    var selectedExamFilterId by remember { mutableStateOf(initialExamId.takeIf { it > 0L }) }
    var subjectViewMode by remember { mutableStateOf("SEPARATE") }
    var initializedFromArgs by remember { mutableStateOf(false) }

    LaunchedEffect(activeSubTab) {
        when (activeSubTab) {
            RecordsSubTab.BY_SUBJECT -> if (subjectViewMode == "COMBINED") subjectViewMode = "SEPARATE"
            RecordsSubTab.COMBINED -> subjectViewMode = "COMBINED"
            RecordsSubTab.EXPORT -> Unit
        }
    }

    LaunchedEffect(initialGradeCode, initialSection, initialExamId, classGroups) {
        if (!initializedFromArgs) {
            if (initialGradeCode.isNotBlank()) {
                selectedGrade = GradeLevel.fromCode(initialGradeCode)
                selectedSection = initialSection.ifBlank { "All" }
                initializedFromArgs = true
            } else if (classGroups.isNotEmpty()) {
                val preferred = classGroups.firstOrNull { g ->
                    learners.any { it.gradeLevelCode == g.gradeLevelCode } ||
                        exams.any { it.gradeLevelCode == g.gradeLevelCode }
                } ?: classGroups.first()
                selectedGrade = GradeLevel.fromCode(preferred.gradeLevelCode)
                selectedSection = preferred.sectionName.ifBlank { "All" }
                initializedFromArgs = true
            }
        }
    }

    val sectionsInGrade = remember(learners, exams, settings.classSections, selectedGrade) {
        val list = (
            settings.classSections.filter { it.gradeLevelCode == selectedGrade.code }.map { it.sectionName.trim() } +
                learners.filter { it.gradeLevelCode == selectedGrade.code }.map { it.section.trim() } +
                exams.filter { it.gradeLevelCode == selectedGrade.code }.map { it.section.trim() }
            )
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.US) }
            .sorted()
        listOf("All") + list
    }

    val classLearners = remember(learners, selectedGrade, selectedSection) {
        val targetSec = selectedSection.trim()
        learners.filter { l ->
            l.gradeLevelCode == selectedGrade.code &&
                (targetSec == "All" || l.section.trim().equals(targetSec, ignoreCase = true))
        }.sortedWith(compareBy<LearnerEntity> { it.section.trim().lowercase(Locale.US) }.thenBy { it.id })
    }

    val classExams = remember(exams, selectedGrade, selectedSection, classLearners, scanResults, allSheets) {
        val learnerIds = classLearners.map { it.id }.toSet()
        val targetSec = selectedSection.trim()
        exams.filter { ex ->
            val gradeMatch = ex.gradeLevelCode == selectedGrade.code
            val exSec = ex.section.trim()
            val secMatch = targetSec == "All" ||
                exSec.isBlank() ||
                exSec.equals(targetSec, ignoreCase = true) ||
                scanResults.any { r ->
                    r.examId == ex.id && (
                        (r.learnerId != null && r.learnerId in learnerIds) ||
                            r.gradeSection.contains(targetSec, ignoreCase = true)
                        )
                } ||
                allSheets.any { s -> s.examId == ex.id && !s.isAnswerKeySheet && s.learnerId in learnerIds }
            gradeMatch && secMatch
        }
    }

    val subjectGroups = remember(classExams) {
        classExams
            .groupBy { it.subjectName.trim().ifBlank { it.subjectCode } }
            .entries
            .sortedBy { it.key.lowercase(Locale.US) }
            .map { it.key to it.value }
    }

    val displayedExams = remember(classExams, selectedExamFilterId, subjectViewMode) {
        when {
            selectedExamFilterId != null && classExams.any { it.id == selectedExamFilterId } ->
                classExams.filter { it.id == selectedExamFilterId }
            subjectViewMode.startsWith("SUBJ:") -> {
                val targetSubject = subjectViewMode.removePrefix("SUBJ:")
                classExams.filter {
                    it.subjectName.trim().ifBlank { it.subjectCode }.equals(targetSubject, ignoreCase = true)
                }
            }
            else -> classExams
        }
    }

    val displayedExamIds = remember(displayedExams) { displayedExams.map { it.id }.toSet() }
    val classLearnerIds = remember(classLearners) { classLearners.map { it.id }.toSet() }

    val candidateExamResults = remember(scanResults, displayedExamIds) {
        scanResults.filter { it.examId in displayedExamIds }
    }

    val resultsByExamAndLearner = remember(classLearners, displayedExams, candidateExamResults, allSheets) {
        ScoringEngine.resolveLearnerScanMap(
            learners = classLearners,
            exams = displayedExams,
            results = candidateExamResults,
            sheets = allSheets
        )
    }

    val resolvedResultIds = remember(resultsByExamAndLearner) {
        resultsByExamAndLearner.values.map { it.id }.toSet()
    }

    val matchingResults = remember(candidateExamResults, resolvedResultIds, classLearnerIds, selectedGrade, selectedSection) {
        val targetSec = selectedSection.trim()
        candidateExamResults.filter { res ->
            res.id in resolvedResultIds ||
                (res.learnerId != null && res.learnerId in classLearnerIds) ||
                (targetSec == "All" && res.gradeSection.contains(selectedGrade.displayName, ignoreCase = true)) ||
                (targetSec != "All" && res.gradeSection.contains(targetSec, ignoreCase = true))
        }
    }

    val unassignedScans = remember(matchingResults, resolvedResultIds) {
        matchingResults.filter { it.id !in resolvedResultIds }
    }

    val classAverage = remember(matchingResults) {
        if (matchingResults.isEmpty()) 0f
        else matchingResults.map { it.percentage }.average().toFloat()
    }

    val passingLearnersCount = remember(classLearners, displayedExams, resultsByExamAndLearner, settings.passingThresholdPercent) {
        classLearners.count { learner ->
            val scores = displayedExams.mapNotNull { ex -> resultsByExamAndLearner[ex.id to learner.id]?.percentage }
            scores.isNotEmpty() && scores.average().toFloat() >= settings.passingThresholdPercent
        }
    }

    var pendingSaveFile by remember { mutableStateOf<File?>(null) }
    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val src = pendingSaveFile
        if (uri != null && src != null) {
            val ok = ShareAndPrintHelper.copyFileToUri(context, src, uri)
            Toast.makeText(context, if (ok) "Class Record PDF saved" else "Save failed", Toast.LENGTH_SHORT).show()
        }
    }
    val saveExcelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        val src = pendingSaveFile
        if (uri != null && src != null) {
            val ok = ShareAndPrintHelper.copyFileToUri(context, src, uri)
            Toast.makeText(context, if (ok) "Class Record Excel saved" else "Save failed", Toast.LENGTH_SHORT).show()
        }
    }

    fun buildPdfRows(): List<Triple<String, String, String>> {
        val rows = mutableListOf<Triple<String, String, String>>()
        classLearners.forEachIndexed { idx, learner ->
            val seq = String.format(Locale.US, "%03d", idx + 1)
            val scores = displayedExams.mapNotNull { ex ->
                val r = resultsByExamAndLearner[ex.id to learner.id]
                r?.let { "${ex.subjectCode}: ${it.correctCount}/${it.totalItems}" }
            }
            val avg = displayedExams.mapNotNull { ex -> resultsByExamAndLearner[ex.id to learner.id]?.percentage }
                .takeIf { it.isNotEmpty() }?.average()?.toFloat()
            val avgText = if (avg != null) {
                val status = if (avg >= settings.passingThresholdPercent) "Passed" else "Support"
                "${ScoringEngine.formatPercent(avg)} ($status)"
            } else "Pending"
            rows.add(
                Triple(
                    "#$seq ${learner.fullName}",
                    scores.joinToString(" | ").ifBlank { "No scanned sheets yet" },
                    avgText
                )
            )
        }
        return rows
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
                // Class & Subject Filters Card
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SectionHeader(
                                title = "Select Grade Level & Section",
                                subtitle = "Automatically updates from Class learners, Examinations & Scanned sheets"
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                GradeLevel.entries.forEach { g ->
                                    val count = learners.count { it.gradeLevelCode == g.code }
                                    FilterChip(
                                        selected = selectedGrade == g,
                                        onClick = {
                                            selectedGrade = g
                                            selectedSection = "All"
                                            selectedExamFilterId = null
                                            subjectViewMode = "SEPARATE"
                                        },
                                        label = { Text(if (count > 0) "${g.displayName} ($count)" else g.displayName) }
                                    )
                                }
                            }
                            if (sectionsInGrade.size > 1) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    sectionsInGrade.forEach { sec ->
                                        val secCount = if (sec == "All") {
                                            learners.count { it.gradeLevelCode == selectedGrade.code }
                                        } else {
                                            learners.count {
                                                it.gradeLevelCode == selectedGrade.code && it.section.equals(sec, ignoreCase = true)
                                            }
                                        }
                                        FilterChip(
                                            selected = selectedSection == sec,
                                            onClick = {
                                                selectedSection = sec
                                                selectedExamFilterId = null
                                                subjectViewMode = "SEPARATE"
                                            },
                                            label = { Text(if (sec == "All") "All Sections ($secCount)" else "Sec. $sec ($secCount)") }
                                        )
                                    }
                                }
                            }
                            if (subjectGroups.size >= 2) {
                                Text(
                                    text = "Subjects in Section (${subjectGroups.size}) — View Separately or Combined",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    FilterChip(
                                        selected = subjectViewMode == "SEPARATE" && selectedExamFilterId == null,
                                        onClick = {
                                            subjectViewMode = "SEPARATE"
                                            selectedExamFilterId = null
                                            onSelectSubTab(RecordsSubTab.BY_SUBJECT)
                                        },
                                        label = { Text("Separate by Subject") },
                                        modifier = Modifier.testTag("class_record_separate_subjects_chip")
                                    )
                                    FilterChip(
                                        selected = subjectViewMode == "COMBINED" && selectedExamFilterId == null,
                                        onClick = {
                                            subjectViewMode = "COMBINED"
                                            selectedExamFilterId = null
                                            onSelectSubTab(RecordsSubTab.COMBINED)
                                        },
                                        label = { Text("Combined Matrix") },
                                        modifier = Modifier.testTag("class_record_combined_subjects_chip")
                                    )
                                    subjectGroups.forEach { (subjName, subjExams) ->
                                        val tagKey = "SUBJ:$subjName"
                                        FilterChip(
                                            selected = subjectViewMode == tagKey && selectedExamFilterId == null,
                                            onClick = {
                                                subjectViewMode = tagKey
                                                selectedExamFilterId = null
                                            },
                                            label = { Text("$subjName (${subjExams.size})") }
                                        )
                                    }
                                }
                            }
                            if (classExams.isNotEmpty()) {
                                Text("Filter by Examination", style = MaterialTheme.typography.labelLarge)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    FilterChip(
                                        selected = selectedExamFilterId == null,
                                        onClick = { selectedExamFilterId = null },
                                        label = { Text("All Exams (${classExams.size})") }
                                    )
                                    classExams.forEach { ex ->
                                        FilterChip(
                                            selected = selectedExamFilterId == ex.id,
                                            onClick = {
                                                selectedExamFilterId = if (selectedExamFilterId == ex.id) null else ex.id
                                            },
                                            label = { Text("${ex.subjectCode} ${ex.termLabel} ${ex.examTypeCode}") }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Live KPI Summary Row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ClassRecordStatCard("Learners", "${classLearners.size}", NavyPrimary, Modifier.weight(1f))
                        ClassRecordStatCard("Exams", "${displayedExams.size}", SchoolGreen, Modifier.weight(1f))
                        ClassRecordStatCard("Scanned", "${matchingResults.size}", AccentAmber, Modifier.weight(1f))
                        ClassRecordStatCard(
                            "Class Avg",
                            if (matchingResults.isEmpty()) "—" else ScoringEngine.formatPercent(classAverage),
                            SchoolGreen,
                            Modifier.weight(1f)
                        )
                    }
                    if (matchingResults.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Passing (${settings.passingThresholdPercent.toInt()}+%): $passingLearnersCount of ${classLearners.size} learner(s)",
                            style = MaterialTheme.typography.labelMedium,
                            color = SchoolGreen
                        )
                    }
                }

                // Export Actions
                if (classLearners.isNotEmpty() || matchingResults.isNotEmpty()) {
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        val file = withContext(Dispatchers.IO) {
                                            ExcelWorkbookCodec.exportClassRecordBookXlsx(
                                                context = context,
                                                schoolName = settings.schoolName,
                                                gradeLevel = selectedGrade,
                                                sectionName = if (selectedSection == "All") "" else selectedSection,
                                                learners = classLearners,
                                                exams = displayedExams,
                                                results = matchingResults,
                                                passingThresholdPercent = settings.passingThresholdPercent
                                            )
                                        }
                                        pendingSaveFile = file
                                        saveExcelLauncher.launch(file.name)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen),
                                modifier = Modifier.testTag("export_class_record_excel")
                            ) {
                                Icon(Icons.Default.TableChart, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Save Class Record Excel")
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val file = withContext(Dispatchers.IO) {
                                            ExcelWorkbookCodec.exportClassRecordBookXlsx(
                                                context = context,
                                                schoolName = settings.schoolName,
                                                gradeLevel = selectedGrade,
                                                sectionName = if (selectedSection == "All") "" else selectedSection,
                                                learners = classLearners,
                                                exams = displayedExams,
                                                results = matchingResults,
                                                passingThresholdPercent = settings.passingThresholdPercent
                                            )
                                        }
                                        ShareAndPrintHelper.shareFile(
                                            context,
                                            file,
                                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                            "Share Class Record Excel"
                                        )
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Share Excel")
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val file = withContext(Dispatchers.IO) {
                                            PdfReportGenerator.generateClassRecordBookPdf(
                                                context = context,
                                                schoolName = settings.schoolName,
                                                gradeLevel = selectedGrade,
                                                sectionName = if (selectedSection == "All") "" else selectedSection,
                                                learnerRows = buildPdfRows(),
                                                examCount = displayedExams.size,
                                                scannedCount = matchingResults.size,
                                                classAveragePercent = classAverage
                                            )
                                        }
                                        pendingSaveFile = file
                                        savePdfLauncher.launch(file.name)
                                    }
                                }
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Save PDF")
                            }
                        }
                    }
                }

                val showSeparateBySubject = activeSubTab != RecordsSubTab.EXPORT &&
                    subjectGroups.size >= 2 &&
                    subjectViewMode == "SEPARATE" &&
                    selectedExamFilterId == null &&
                    classLearners.isNotEmpty()

                if (activeSubTab != RecordsSubTab.EXPORT) {
                // Learner Class Record Rows
                item {
                    SectionHeader(
                        title = if (showSeparateBySubject) {
                            "Class Records by Subject (${subjectGroups.size} Subjects)"
                        } else {
                            "Learner Class Record (${classLearners.size})"
                        },
                        subtitle = if (showSeparateBySubject) {
                            "Displayed separately per subject — tap any scored exam pill to inspect"
                        } else {
                            "Tap any scored exam pill to open item-by-item review"
                        }
                    )
                }

                if (classLearners.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.MenuBook,
                            title = "No Learners in ${selectedGrade.displayName}${if (selectedSection != "All") " - $selectedSection" else ""}",
                            message = "Add learners in Class or create an examination to populate this class record automatically.",
                            actionLabel = "Go to Class",
                            onAction = onOpenLearners
                        )
                    }
                } else if (showSeparateBySubject) {
                    subjectGroups.forEach { (subjectName, subjExams) ->
                        val subjExamIds = subjExams.map { it.id }.toSet()
                        val subjResults = matchingResults.filter { it.examId in subjExamIds }
                        val subjAvg = if (subjResults.isNotEmpty()) {
                            subjResults.map { it.percentage }.average().toFloat()
                        } else null

                        item(key = "subject_hdr_$subjectName") {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                                border = BorderStroke(1.dp, NavyPrimary.copy(alpha = 0.25f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = subjectName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = NavyPrimary
                                        )
                                        Text(
                                            text = "${subjExams.size} exam(s) • ${subjResults.size} scanned sheet(s)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = subjAvg?.let { ScoringEngine.formatPercent(it) } ?: "—",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = SchoolGreen
                                        )
                                        Text(
                                            text = "Subject Avg",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        }

                        itemsIndexed(classLearners, key = { _, l -> "subj_${subjectName}_${l.id}" }) { idx, learner ->
                            LearnerClassRecordCard(
                                uniqueNum = String.format(Locale.US, "%03d", idx + 1),
                                learner = learner,
                                examsToDisplay = subjExams,
                                resultsByExamAndLearner = resultsByExamAndLearner,
                                passingThresholdPercent = settings.passingThresholdPercent,
                                onOpenResult = onOpenResult
                            )
                        }
                    }
                } else {
                    itemsIndexed(classLearners, key = { _, l -> l.id }) { idx, learner ->
                        LearnerClassRecordCard(
                            uniqueNum = String.format(Locale.US, "%03d", idx + 1),
                            learner = learner,
                            examsToDisplay = displayedExams,
                            resultsByExamAndLearner = resultsByExamAndLearner,
                            passingThresholdPercent = settings.passingThresholdPercent,
                            onOpenResult = onOpenResult
                        )
                    }
                }

                if (unassignedScans.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Unassigned / Numbered Sheet Scans (${unassignedScans.size})",
                            subtitle = "Scanned sheets not yet linked to a registered learner ID"
                        )
                    }
                    itemsIndexed(unassignedScans, key = { _, r -> r.id }) { _, res ->
                        val exam = exams.firstOrNull { it.id == res.examId }
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenResult(res.id) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(res.learnerName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${exam?.subjectName ?: "Exam"} • ${res.sheetCode}",
                                        fontFamily = MonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                Text(
                                    text = "${res.correctCount}/${res.totalItems} (${ScoringEngine.formatPercent(res.percentage)})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (res.percentage >= settings.passingThresholdPercent) SchoolGreen else ErrorCrimson
                                )
                            }
                        }
                    }
                }

                if (displayedExams.isEmpty() && classLearners.isNotEmpty()) {
                    item {
                        OutlinedButton(
                            onClick = onOpenExaminations,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Create or Assign an Examination for ${selectedGrade.displayName}")
                        }
                    }
                }
                } // end activeSubTab != RecordsSubTab.EXPORT
            }
        }
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LearnerClassRecordCard(
    uniqueNum: String,
    learner: LearnerEntity,
    examsToDisplay: List<ExamEntity>,
    resultsByExamAndLearner: Map<Pair<Long, Long>, ScanResultEntity>,
    passingThresholdPercent: Float,
    onOpenResult: (Long) -> Unit
) {
    val learnerScores = examsToDisplay.mapNotNull { ex ->
        resultsByExamAndLearner[ex.id to learner.id]?.let { ex to it }
    }
    val avgPct = if (learnerScores.isNotEmpty()) {
        learnerScores.map { it.second.percentage }.average().toFloat()
    } else null

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = NavyPrimary.copy(alpha = 0.1f)
                    ) {
                        Text(
                            text = uniqueNum,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = NavyPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Column {
                        Text(
                            text = learner.fullName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val secInfo = if (learner.section.isNotBlank()) "Sec. ${learner.section}" else "No Section"
                        val lrnInfo = if (learner.learnerNumberId.isNotBlank()) " • ID: ${learner.learnerNumberId}" else ""
                        Text(
                            text = "$secInfo$lrnInfo",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (avgPct != null) ScoringEngine.formatPercent(avgPct) else "Pending",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            avgPct == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            avgPct >= passingThresholdPercent -> SchoolGreen
                            else -> ErrorCrimson
                        }
                    )
                    Text(
                        text = "${learnerScores.size}/${examsToDisplay.size} exams",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (examsToDisplay.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    examsToDisplay.forEach { ex ->
                        val res = resultsByExamAndLearner[ex.id to learner.id]
                        val bg = when {
                            res == null -> MaterialTheme.colorScheme.surfaceVariant
                            res.percentage >= passingThresholdPercent -> SchoolGreen.copy(alpha = 0.12f)
                            else -> ErrorCrimson.copy(alpha = 0.12f)
                        }
                        val fg = when {
                            res == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            res.percentage >= passingThresholdPercent -> SchoolGreen
                            else -> ErrorCrimson
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = bg,
                            border = BorderStroke(1.dp, fg.copy(alpha = 0.25f)),
                            modifier = if (res != null) {
                                Modifier.clickable { onOpenResult(res.id) }
                            } else Modifier
                        ) {
                            Text(
                                text = if (res != null) {
                                    "${ex.subjectName} (${ex.examTypeCode}): ${res.correctCount}/${res.totalItems}"
                                } else {
                                    "${ex.subjectName} (${ex.examTypeCode}): —"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = fg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClassRecordStatCard(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
