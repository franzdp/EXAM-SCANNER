package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ExamEntity
import com.example.data.local.LearnerEntity
import com.example.data.model.ExamType
import com.example.data.model.GradeLevel
import com.example.data.model.ItemDifficultyLevel
import com.example.data.repository.SheetGenerationResult
import com.example.domain.export.ExcelWorkbookCodec
import com.example.domain.export.PdfReportGenerator
import com.example.domain.export.ShareAndPrintHelper
import com.example.domain.omr.PdfAnswerSheetGenerator
import com.example.domain.scoring.ScoringEngine
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SchoolTopBar
import com.example.ui.components.SectionHeader
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.SchoolGreen
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExamRecordsScreen(
    viewModel: MainViewModel,
    initialExamId: Long,
    onBack: () -> Unit,
    onGoCreateExam: () -> Unit,
    onGoEditExam: (Long) -> Unit,
    onGoGenerateSheets: (examId: Long, gradeCode: String, section: String) -> Unit,
    onGoAnswerKey: (Long) -> Unit,
    onGoScanner: (Long) -> Unit,
    onGoScanKey: (Long) -> Unit,
    onGoReports: (Long) -> Unit,
    onGoClassRecords: (gradeCode: String, section: String, examId: Long) -> Unit,
    onOpenResult: (Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    val exams by viewModel.exams.collectAsStateWithLifecycle()
    val allResults by viewModel.scanResults.collectAsStateWithLifecycle()
    val allKeys by viewModel.answerKeys.collectAsStateWithLifecycle()

    var subjectFilter by remember { mutableStateOf("All") }
    var gradeFilter by remember { mutableStateOf<GradeLevel?>(null) }
    var termFilter by remember { mutableStateOf("All") }
    var typeFilter by remember { mutableStateOf<ExamType?>(null) }
    var selectedExam by remember { mutableStateOf<ExamEntity?>(null) }
    var deletingExam by remember { mutableStateOf<ExamEntity?>(null) }

    LaunchedEffect(exams, initialExamId) {
        if (initialExamId > 0 && selectedExam == null) {
            selectedExam = exams.firstOrNull { it.id == initialExamId }
        } else if (selectedExam != null) {
            val refreshed = exams.firstOrNull { it.id == selectedExam!!.id }
            if (refreshed != null) selectedExam = refreshed
        }
    }

    BackHandler(enabled = selectedExam != null) {
        selectedExam = null
    }

    val filteredExams = remember(exams, subjectFilter, gradeFilter, termFilter, typeFilter) {
        exams.filter { ex ->
            (subjectFilter == "All" || ex.subjectName == subjectFilter) &&
                (gradeFilter == null || ex.gradeLevelCode == gradeFilter!!.code) &&
                (termFilter == "All" || ex.termLabel == termFilter) &&
                (typeFilter == null || ex.examTypeCode == typeFilter!!.code)
        }
    }

    Scaffold(
        topBar = {
            val active = selectedExam
            SchoolTopBar(
                title = active?.subjectName ?: "Examination",
                subtitle = if (active != null) {
                    val secText = if (active.section.isNotBlank()) " • Sec. ${active.section}" else ""
                    "${GradeLevel.fromCode(active.gradeLevelCode).displayName}$secText • ${active.termLabel} ${active.examTypeCode}"
                } else {
                    "Create, update, request sheets & scan examinations"
                },
                onBack = {
                    if (selectedExam != null) selectedExam = null else onBack()
                }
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
            val activeExam = selectedExam
            if (activeExam != null) {
                ExamDetailView(
                    viewModel = viewModel,
                    exam = activeExam,
                    onGoEditExam = { onGoEditExam(activeExam.id) },
                    onGoGenerateSheets = { g, s -> onGoGenerateSheets(activeExam.id, g, s) },
                    onGoAnswerKey = { onGoAnswerKey(activeExam.id) },
                    onGoScanner = { onGoScanner(activeExam.id) },
                    onGoScanKey = { onGoScanKey(activeExam.id) },
                    onGoReports = { onGoReports(activeExam.id) },
                    onGoClassRecords = { g, s -> onGoClassRecords(g, s, activeExam.id) },
                    onOpenResult = onOpenResult,
                    onRequestDelete = { deletingExam = activeExam }
                )
            } else if (exams.isEmpty()) {
                Box(modifier = Modifier.padding(16.dp)) {
                    EmptyStateCard(
                        icon = Icons.Default.FolderOpen,
                        title = "No Examinations Created Yet",
                        message = "Create your first examination here to update exam details, request Excel forms, download class answer sheets, and scan papers.",
                        actionLabel = "Create New Examination",
                        onAction = onGoCreateExam
                    )
                }
            } else {
                val subjects = listOf("All") + exams.map { it.subjectName }.distinct().sorted()
                val terms = listOf("All") + exams.map { it.termLabel }.distinct().sorted()

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 840.dp)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Button(
                            onClick = onGoCreateExam,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("create_new_exam_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen)
                        ) {
                            Icon(Icons.Default.AddCircle, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Create New Examination",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    item {
                        SectionHeader(
                            title = "Created Examinations (${filteredExams.size})",
                            subtitle = "Select an examination to open its workspace (Update, Request, Scan & Sheets)"
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            subjects.forEach { s ->
                                FilterChip(
                                    selected = subjectFilter == s,
                                    onClick = { subjectFilter = s },
                                    label = { Text(s) }
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = gradeFilter == null,
                                onClick = { gradeFilter = null },
                                label = { Text("All Grades") }
                            )
                            GradeLevel.entries.forEach { g ->
                                FilterChip(
                                    selected = gradeFilter == g,
                                    onClick = { gradeFilter = g },
                                    label = { Text(g.displayName) }
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            terms.forEach { t ->
                                FilterChip(
                                    selected = termFilter == t,
                                    onClick = { termFilter = t },
                                    label = { Text(t) }
                                )
                            }
                            ExamType.entries.forEach { et ->
                                FilterChip(
                                    selected = typeFilter == et,
                                    onClick = { typeFilter = if (typeFilter == et) null else et },
                                    label = { Text(et.code) }
                                )
                            }
                        }
                    }

                    val grouped = filteredExams.groupBy { it.subjectName }
                    grouped.forEach { (subjectName, subjExams) ->
                        item(key = "hdr_$subjectName") {
                            Text(
                                text = subjectName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = NavyPrimary
                            )
                        }
                        items(subjExams, key = { it.id }) { exam ->
                            val scannedCount = allResults.count { it.examId == exam.id }
                            val hasKey = allKeys.any { it.examId == exam.id }
                            val dateStr = SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date(exam.examDateMillis))
                            val secPart = if (exam.section.isNotBlank()) " • Sec. ${exam.section}" else ""
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedExam = exam },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "${GradeLevel.fromCode(exam.gradeLevelCode).displayName}$secPart • ${exam.termLabel} • ${ExamType.fromCode(exam.examTypeCode).displayName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${exam.totalItems} items (MCQ ${exam.mcqCount}, T/F ${exam.tfCount}) • $dateStr",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${if (hasKey) "Key Ready" else "No Key Yet"} • $scannedCount sheet(s) scanned",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (hasKey) SchoolGreen else MaterialTheme.colorScheme.error
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedButton(onClick = { selectedExam = exam }) {
                                            Icon(Icons.Default.FolderOpen, contentDescription = null)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Workspace")
                                        }
                                        OutlinedButton(onClick = { onGoEditExam(exam.id) }) {
                                            Icon(Icons.Default.Edit, contentDescription = null)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Update")
                                        }
                                        Button(
                                            onClick = { onGoScanner(exam.id) },
                                            colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen)
                                        ) {
                                            Icon(Icons.Default.CameraAlt, contentDescription = null)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Scan")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    deletingExam?.let { target ->
        ConfirmActionDialog(
            title = "Delete Examination?",
            message = "Delete ${target.subjectName} (${GradeLevel.fromCode(target.gradeLevelCode).displayName} ${target.termLabel} ${target.examTypeCode}) and all its generated sheets and scanned results?",
            confirmLabel = "Delete Exam",
            isDestructive = true,
            onConfirm = {
                scope.launch {
                    viewModel.deleteExam(target.id)
                    if (selectedExam?.id == target.id) selectedExam = null
                    deletingExam = null
                }
            },
            onDismiss = { deletingExam = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExamDetailView(
    viewModel: MainViewModel,
    exam: ExamEntity,
    onGoEditExam: () -> Unit,
    onGoGenerateSheets: (gradeCode: String, section: String) -> Unit,
    onGoAnswerKey: () -> Unit,
    onGoScanner: () -> Unit,
    onGoScanKey: () -> Unit,
    onGoReports: () -> Unit,
    onGoClassRecords: (gradeCode: String, section: String) -> Unit,
    onOpenResult: (Long) -> Unit,
    onRequestDelete: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val liveExam by viewModel.observeExam(exam.id).collectAsStateWithLifecycle(initialValue = exam)
    val currentExam = liveExam ?: exam
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val learners by viewModel.learners.collectAsStateWithLifecycle()
    val exams by viewModel.exams.collectAsStateWithLifecycle()
    val sheets by viewModel.observeSheets(currentExam.id).collectAsStateWithLifecycle(initialValue = emptyList())
    val results by viewModel.observeResultsForExam(currentExam.id).collectAsStateWithLifecycle(initialValue = emptyList())
    val keyEntity by viewModel.observeKey(currentExam.id).collectAsStateWithLifecycle(initialValue = null)
    val logs by viewModel.observeLogsForExam(currentExam.id).collectAsStateWithLifecycle(initialValue = emptyList())

    var targetGrade by remember(currentExam.id) {
        mutableStateOf(GradeLevel.fromCode(currentExam.gradeLevelCode))
    }
    var targetSection by remember(currentExam.id) {
        mutableStateOf(currentExam.section.ifBlank { "All" })
    }
    var generatedLearnerPdf by remember(currentExam.id) { mutableStateOf<File?>(null) }
    var generatedKeyPdf by remember(currentExam.id) { mutableStateOf<File?>(null) }
    var generatedItemAnalysisPdf by remember(currentExam.id) { mutableStateOf<File?>(null) }
    var generatedItemAnalysisExcel by remember(currentExam.id) { mutableStateOf<File?>(null) }
    var itemAnalysisStatus by remember(currentExam.id) { mutableStateOf<String?>(null) }
    var isGeneratingItemAnalysis by remember(currentExam.id) { mutableStateOf(false) }
    var workspaceStatus by remember(currentExam.id) { mutableStateOf<String?>(null) }
    var isGenerating by remember(currentExam.id) { mutableStateOf(false) }
    var pendingSaveFile by remember { mutableStateOf<File?>(null) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val src = pendingSaveFile
        if (uri != null && src != null) {
            val ok = ShareAndPrintHelper.copyFileToUri(context, src, uri)
            Toast.makeText(
                context,
                if (ok) "PDF saved to device" else "Failed to save PDF",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val saveExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        val src = pendingSaveFile
        if (uri != null && src != null) {
            val ok = ShareAndPrintHelper.copyFileToUri(context, src, uri)
            Toast.makeText(
                context,
                if (ok) "Excel report saved to device" else "Failed to save Excel",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val sectionsForTargetGrade = remember(learners, settings.classSections, exams, targetGrade) {
        val list = (
            settings.classSections.filter { it.gradeLevelCode == targetGrade.code }.map { it.sectionName.trim() } +
                learners.filter { it.gradeLevelCode == targetGrade.code }.map { it.section.trim() } +
                exams.filter { it.gradeLevelCode == targetGrade.code }.map { it.section.trim() }
            )
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.US) }
            .sorted()
        listOf("All") + list
    }

    val classLearners = remember(learners, targetGrade, targetSection) {
        learners.filter { l ->
            l.gradeLevelCode == targetGrade.code &&
                (targetSection == "All" || l.section.equals(targetSection, ignoreCase = true))
        }.sortedWith(compareBy<LearnerEntity> { it.section.lowercase(Locale.US) }.thenBy { it.id })
    }

    val learnerSheets = sheets.filter { !it.isAnswerKeySheet }
    val selectedSectionArg = if (targetSection == "All") "" else targetSection

    val selectedLearnerIds = remember(currentExam.id, targetGrade, targetSection) {
        mutableStateListOf<Long>()
    }
    var hasInitializedLearnerSelection by remember(currentExam.id, targetGrade, targetSection) {
        mutableStateOf(false)
    }
    LaunchedEffect(classLearners, currentExam.id, targetGrade, targetSection) {
        val validIds = classLearners.map { it.id }.toSet()
        selectedLearnerIds.retainAll { it in validIds }
        if (!hasInitializedLearnerSelection && classLearners.isNotEmpty()) {
            selectedLearnerIds.clear()
            selectedLearnerIds.addAll(classLearners.map { it.id })
            hasInitializedLearnerSelection = true
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 840.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Exam Summary Header Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val secInfo = if (currentExam.section.isNotBlank()) " • Sec. ${currentExam.section}" else ""
                        Text(
                            text = "${currentExam.subjectName} • ${GradeLevel.fromCode(currentExam.gradeLevelCode).displayName}$secInfo",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onGoEditExam) {
                            Icon(Icons.Default.Edit, contentDescription = "Update Exam", tint = NavyPrimary)
                        }
                        IconButton(onClick = onRequestDelete) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Exam", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                    Text("${currentExam.schoolName} • ${currentExam.termLabel} • ${ExamType.fromCode(currentExam.examTypeCode).displayName}")
                    if (currentExam.teacherName.isNotBlank()) {
                        Text("Teacher: ${currentExam.teacherName}")
                    }
                    Text("Items: ${currentExam.totalItems} (MCQ ${currentExam.mcqCount} × ${currentExam.mcqChoicesCount} choices, T/F ${currentExam.tfCount})")
                    Text("Answer Key: ${if (keyEntity != null) "v${keyEntity!!.currentVersion} Ready" else "Missing"} • Sheets: ${learnerSheets.size} • Scanned: ${results.size}")
                }
            }
        }

        // Workspace Quick Actions: Update, Scan, Answer Key, Scan AS_KEY, Reports, Class Record
        item {
            SectionHeader(
                title = "Examination Workspace",
                subtitle = "Update exam details, enter or scan answer key, scan learners' answers & open class records"
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onGoEditExam,
                    modifier = Modifier.testTag("workspace_update_exam_button")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Update Exam")
                }
                Button(
                    onClick = onGoScanner,
                    colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen),
                    modifier = Modifier.testTag("workspace_scan_button")
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Scan Learners' Answers")
                }
                OutlinedButton(
                    onClick = onGoAnswerKey,
                    modifier = Modifier.testTag("workspace_enter_key_button")
                ) {
                    Icon(Icons.Default.Key, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Enter Answer Key")
                }
                OutlinedButton(
                    onClick = onGoScanKey,
                    modifier = Modifier.testTag("workspace_scan_key_button")
                ) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Scan Answer Key")
                }
                OutlinedButton(onClick = onGoReports) {
                    Icon(Icons.Default.Analytics, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Item Analysis")
                }
                OutlinedButton(onClick = { onGoClassRecords(targetGrade.code, selectedSectionArg) }) {
                    Icon(Icons.Default.MenuBook, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Class Record")
                }
            }
        }

        // Integrated Class Selector (Grade & Section) -> Request Answer Sheets (All or Specific Learners)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionHeader(
                        title = "Request Answer Sheets (All or Specific Learners)",
                        subtitle = "Choose grade & section, pick all or specific learners, then generate PDF with QR codes"
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        GradeLevel.entries.forEach { g ->
                            val count = learners.count { it.gradeLevelCode == g.code }
                            FilterChip(
                                selected = targetGrade == g,
                                onClick = {
                                    targetGrade = g
                                    targetSection = "All"
                                },
                                label = { Text(if (count > 0) "${g.displayName} ($count)" else g.displayName) }
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        sectionsForTargetGrade.forEach { sec ->
                            val secCount = if (sec == "All") {
                                learners.count { it.gradeLevelCode == targetGrade.code }
                            } else {
                                learners.count {
                                    it.gradeLevelCode == targetGrade.code && it.section.equals(sec, ignoreCase = true)
                                }
                            }
                            FilterChip(
                                selected = targetSection == sec,
                                onClick = { targetSection = sec },
                                label = {
                                    Text(if (sec == "All") "All Sections ($secCount)" else "Sec. $sec ($secCount)")
                                }
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val secLabel = if (targetSection == "All") "All Sections" else "Sec. $targetSection"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${targetGrade.displayName} ($secLabel) • ${classLearners.size} learner(s)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = NavyPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                if (classLearners.isNotEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(
                                            onClick = {
                                                selectedLearnerIds.clear()
                                                selectedLearnerIds.addAll(classLearners.map { it.id })
                                            },
                                            modifier = Modifier.testTag("select_all_learners_sheets_button")
                                        ) {
                                            Text("Select All")
                                        }
                                        TextButton(
                                            onClick = { selectedLearnerIds.clear() },
                                            modifier = Modifier.testTag("clear_learners_sheets_button")
                                        ) {
                                            Text("Clear")
                                        }
                                    }
                                }
                            }

                            if (classLearners.isNotEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 220.dp)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    classLearners.forEachIndexed { idx, learner ->
                                        val isChecked = learner.id in selectedLearnerIds
                                        val hasExistingSheet = learnerSheets.any { it.learnerId == learner.id }
                                        val uniqueNo = String.format(Locale.US, "%03d", idx + 1)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    if (isChecked) selectedLearnerIds.remove(learner.id)
                                                    else selectedLearnerIds.add(learner.id)
                                                }
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Checkbox(
                                                checked = isChecked,
                                                onCheckedChange = { checked ->
                                                    if (checked) {
                                                        if (learner.id !in selectedLearnerIds) selectedLearnerIds.add(learner.id)
                                                    } else {
                                                        selectedLearnerIds.remove(learner.id)
                                                    }
                                                }
                                            )
                                            Text(
                                                text = "#$uniqueNo ${learner.fullName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (hasExistingSheet) {
                                                Surface(
                                                    color = SchoolGreen.copy(alpha = 0.14f),
                                                    shape = RoundedCornerShape(4.dp)
                                                ) {
                                                    Text(
                                                        text = "Sheet Ready",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = SchoolGreen,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = "No learners in this section yet — requesting will generate 30 numbered sheets, or add learners in Class first.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    val chosenLearners = classLearners.filter { it.id in selectedLearnerIds }
                    val anySelectedHasSheet = chosenLearners.any { cl -> learnerSheets.any { it.learnerId == cl.id } }

                    Button(
                        onClick = {
                            scope.launch {
                                isGenerating = true
                                workspaceStatus = null
                                val seqMap = classLearners.mapIndexed { idx, l -> l.id to (idx + 1) }.toMap()
                                val unassignedCount = if (classLearners.isEmpty()) 30 else 0
                                when (
                                    val res = viewModel.generateSheets(
                                        exam = currentExam,
                                        selectedLearners = chosenLearners,
                                        unassignedCount = unassignedCount,
                                        preferredSequenceByLearnerId = seqMap
                                    )
                                ) {
                                    is SheetGenerationResult.Error -> {
                                        workspaceStatus = res.message
                                    }
                                    is SheetGenerationResult.Success -> {
                                        val secSlug = if (selectedSectionArg.isNotBlank()) "_${selectedSectionArg.replace(" ", "")}" else ""
                                        val learnerFile = withContext(Dispatchers.IO) {
                                            PdfAnswerSheetGenerator.generatePdf(
                                                context = context,
                                                exam = currentExam,
                                                sheets = res.learnerSheets,
                                                fileName = "AnswerSheets_${currentExam.subjectCode}_${targetGrade.code}${secSlug}_${currentExam.examTypeCode}.pdf"
                                            )
                                        }
                                        val keyFile = withContext(Dispatchers.IO) {
                                            PdfAnswerSheetGenerator.generatePdf(
                                                context = context,
                                                exam = currentExam,
                                                sheets = listOf(res.answerKeySheet),
                                                fileName = "AnswerKeySheet_AS_KEY_${currentExam.subjectCode}_${currentExam.gradeLevelCode}_${currentExam.examTypeCode}.pdf"
                                            )
                                        }
                                        generatedLearnerPdf = learnerFile
                                        generatedKeyPdf = keyFile
                                        workspaceStatus = if (chosenLearners.isNotEmpty()) {
                                            "Ready: ${res.learnerSheets.size} answer sheet(s) for ${targetGrade.displayName} ${if (selectedSectionArg.isNotBlank()) "Sec. $selectedSectionArg" else ""} + AS_KEY PDF."
                                        } else {
                                            "Ready: 30 numbered answer sheets + AS_KEY PDF."
                                        }
                                    }
                                }
                                isGenerating = false
                            }
                        },
                        enabled = !isGenerating && (classLearners.isEmpty() || chosenLearners.isNotEmpty()),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("workspace_download_sheets_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                isGenerating -> "Generating Answer Sheets..."
                                classLearners.isEmpty() -> "Request Answer Sheets (30 Numbered)"
                                chosenLearners.isEmpty() -> "Select at least 1 Learner Above"
                                anySelectedHasSheet && chosenLearners.size == classLearners.size ->
                                    "Request Another Set (All ${chosenLearners.size} Learners)"
                                anySelectedHasSheet ->
                                    "Request Another Set (${chosenLearners.size} Selected)"
                                else ->
                                    "Request Answer Sheets (${chosenLearners.size} Selected)"
                            }
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                scope.launch {
                                    val xlsx = withContext(Dispatchers.IO) {
                                        ExcelWorkbookCodec.generateEditableLearnerFormXlsx(
                                            context = context,
                                            exam = currentExam,
                                            existingLearners = learners,
                                            targetGradeCode = targetGrade.code,
                                            targetSection = selectedSectionArg
                                        )
                                    }
                                    ShareAndPrintHelper.shareFileViaMessenger(
                                        context = context,
                                        file = xlsx,
                                        mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        chooserTitle = "Send Editable Excel Form via Messenger"
                                    )
                                    workspaceStatus = "Generated ${xlsx.name} and opened Messenger."
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                            modifier = Modifier.testTag("workspace_request_excel_button")
                        ) {
                            Icon(Icons.Default.Send, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Request Excel & Open Messenger")
                        }

                        OutlinedButton(
                            onClick = { onGoGenerateSheets(targetGrade.code, selectedSectionArg) }
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Full Sheet Generator")
                        }
                    }

                    if (workspaceStatus != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = workspaceStatus!!,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }

        generatedLearnerPdf?.let { pdfFile ->
            item {
                PdfActionCard(
                    title = "Class Answer Sheets PDF",
                    subtitle = pdfFile.name,
                    onOpen = { ShareAndPrintHelper.openFile(context, pdfFile, "application/pdf") },
                    onSave = {
                        pendingSaveFile = pdfFile
                        savePdfLauncher.launch(pdfFile.name)
                    },
                    onPrint = { ShareAndPrintHelper.printPdfFile(context, pdfFile, pdfFile.nameWithoutExtension) },
                    onShare = { ShareAndPrintHelper.shareFile(context, pdfFile, "application/pdf", "Share Learner Answer Sheets") }
                )
            }
        }

        generatedKeyPdf?.let { keyFile ->
            item {
                PdfActionCard(
                    title = "Official Answer Key Sheet (AS_KEY)",
                    subtitle = keyFile.name,
                    onOpen = { ShareAndPrintHelper.openFile(context, keyFile, "application/pdf") },
                    onSave = {
                        pendingSaveFile = keyFile
                        savePdfLauncher.launch(keyFile.name)
                    },
                    onPrint = { ShareAndPrintHelper.printPdfFile(context, keyFile, keyFile.nameWithoutExtension) },
                    onShare = { ShareAndPrintHelper.shareFile(context, keyFile, "application/pdf", "Share AS_KEY Sheet") }
                )
            }
        }

        // Per-Exam Item Analysis Reporting (On Request)
        item {
            val keyMap = remember(keyEntity?.answersJson) {
                keyEntity?.let { ScoringEngine.decodeKeyMap(it.answersJson) }.orEmpty()
            }
            val examAnalytics = remember(currentExam, keyMap, results, learnerSheets.size, settings.passingThresholdPercent) {
                ScoringEngine.computeClassAnalytics(
                    exam = currentExam,
                    answerKey = keyMap,
                    results = results,
                    totalAssignedSheets = learnerSheets.size,
                    passingThresholdPercent = settings.passingThresholdPercent
                )
            }
            val masteredCount = examAnalytics.itemStats.count { it.difficultyLevel == ItemDifficultyLevel.MASTERED }
            val reteachingCount = examAnalytics.itemStats.count { it.difficultyLevel == ItemDifficultyLevel.NEEDS_RETEACHING }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionHeader(
                        title = "Item Analysis Report (Per Exam)",
                        subtitle = "Generate PDF & Excel item difficulty, common wrong choices & mastery report"
                    )
                    Text(
                        text = if (results.isEmpty()) {
                            "0 sheets scanned yet — scan learner answer sheets to populate item statistics, or generate a blank item breakdown."
                        } else {
                            "${results.size} examinee(s) • MPS ${ScoringEngine.formatPercent(examAnalytics.classAveragePercent)} • Mastered: $masteredCount • Reteach (<50%): $reteachingCount"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                isGeneratingItemAnalysis = true
                                val (pdfFile, xlsxFile) = withContext(Dispatchers.IO) {
                                    val pdf = PdfReportGenerator.generateItemAnalysisReportPdf(context, currentExam, examAnalytics)
                                    val xlsx = ExcelWorkbookCodec.exportItemAnalysisXlsx(context, currentExam, examAnalytics)
                                    pdf to xlsx
                                }
                                generatedItemAnalysisPdf = pdfFile
                                generatedItemAnalysisExcel = xlsxFile
                                itemAnalysisStatus = "Generated Item Analysis PDF & Excel for ${currentExam.subjectName}."
                                isGeneratingItemAnalysis = false
                            }
                        },
                        enabled = !isGeneratingItemAnalysis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("workspace_generate_item_analysis_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                    ) {
                        Icon(Icons.Default.Analytics, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (isGeneratingItemAnalysis) "Generating Item Analysis..."
                            else "Generate Item Analysis Report"
                        )
                    }

                    if (itemAnalysisStatus != null) {
                        Text(
                            text = itemAnalysisStatus!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = SchoolGreen
                        )
                    }

                    generatedItemAnalysisPdf?.let { pdfFile ->
                        PdfActionCard(
                            title = "Item Analysis Report (PDF)",
                            subtitle = pdfFile.name,
                            onOpen = { ShareAndPrintHelper.openFile(context, pdfFile, "application/pdf") },
                            onSave = {
                                pendingSaveFile = pdfFile
                                savePdfLauncher.launch(pdfFile.name)
                            },
                            onPrint = { ShareAndPrintHelper.printPdfFile(context, pdfFile, pdfFile.nameWithoutExtension) },
                            onShare = { ShareAndPrintHelper.shareFile(context, pdfFile, "application/pdf", "Share Item Analysis PDF") }
                        )
                    }

                    generatedItemAnalysisExcel?.let { xlsxFile ->
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    pendingSaveFile = xlsxFile
                                    saveExcelLauncher.launch(xlsxFile.name)
                                }
                            ) {
                                Icon(Icons.Default.TableChart, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Save Item Analysis Excel")
                            }
                            OutlinedButton(
                                onClick = {
                                    ShareAndPrintHelper.shareFile(
                                        context,
                                        xlsxFile,
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "Share Item Analysis Excel"
                                    )
                                }
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Share Excel")
                            }
                            OutlinedButton(onClick = onGoReports) {
                                Icon(Icons.Default.Analytics, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("View Full Analysis")
                            }
                        }
                    }
                }
            }
        }

        // Scanned Learner Scores
        item {
            SectionHeader(
                title = "Scanned Learner Scores (${results.size})",
                subtitle = "Tap any learner to inspect item-by-item comparison or export individual PDF"
            )
        }

        if (results.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No learner answer sheets scanned yet for this examination.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(results, key = { it.id }) { res ->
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
                            Text(res.sheetCode, fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "${res.correctCount}/${res.totalItems}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = NavyPrimary
                            )
                            Text(
                                ScoringEngine.formatPercent(res.percentage),
                                style = MaterialTheme.typography.labelMedium,
                                color = SchoolGreen
                            )
                        }
                    }
                }
            }
        }

        if (logs.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Scanning & Correction History",
                    subtitle = "Immutable audit trail for this examination"
                )
            }
            items(logs.take(20), key = { it.id }) { log ->
                val dt = SimpleDateFormat("MMM dd, hh:mm a", Locale.US).format(Date(log.timestampMillis))
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(log.summary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        if (log.details.isNotBlank()) {
                            Text(log.details, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(dt, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
