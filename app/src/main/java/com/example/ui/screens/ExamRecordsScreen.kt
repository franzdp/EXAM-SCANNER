package com.example.ui.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ExamEntity
import com.example.data.model.ExamType
import com.example.data.model.GradeLevel
import com.example.domain.scoring.ScoringEngine
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SchoolTopBar
import com.example.ui.components.SectionHeader
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.SchoolGreen
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch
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
    onGoGenerateSheets: (Long) -> Unit,
    onGoAnswerKey: (Long) -> Unit,
    onGoScanner: (Long) -> Unit,
    onGoReports: (Long) -> Unit,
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
        }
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
            SchoolTopBar(
                title = selectedExam?.subjectName ?: "Examination Records",
                subtitle = if (selectedExam != null) {
                    "${GradeLevel.fromCode(selectedExam!!.gradeLevelCode).displayName} • ${selectedExam!!.termLabel} ${selectedExam!!.examTypeCode}"
                } else "Subject → Grade → Term → Exam Type",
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
                    onGoGenerateSheets = { onGoGenerateSheets(activeExam.id) },
                    onGoAnswerKey = { onGoAnswerKey(activeExam.id) },
                    onGoScanner = { onGoScanner(activeExam.id) },
                    onGoReports = { onGoReports(activeExam.id) },
                    onOpenResult = onOpenResult,
                    onRequestDelete = { deletingExam = activeExam }
                )
            } else if (exams.isEmpty()) {
                Box(modifier = Modifier.padding(16.dp)) {
                    EmptyStateCard(
                        icon = Icons.Default.FolderOpen,
                        title = "No Examination Records",
                        message = "Created examinations, answer keys, sheet codes, and learner scores will be organized here by Subject, Grade, Term, and Type.",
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
                        SectionHeader(
                            title = "Filter Examination History",
                            subtitle = "Organize by Subject, Grade Level, Term & Exam Type"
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

                    // Hierarchical grouping by Subject -> Grade -> Term -> Type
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
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedExam = exam },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${GradeLevel.fromCode(exam.gradeLevelCode).displayName} • ${exam.termLabel} • ${ExamType.fromCode(exam.examTypeCode).displayName}",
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
    onGoGenerateSheets: () -> Unit,
    onGoAnswerKey: () -> Unit,
    onGoScanner: () -> Unit,
    onGoReports: () -> Unit,
    onOpenResult: (Long) -> Unit,
    onRequestDelete: () -> Unit
) {
    val sheets by viewModel.observeSheets(exam.id).collectAsStateWithLifecycle(initialValue = emptyList())
    val results by viewModel.observeResultsForExam(exam.id).collectAsStateWithLifecycle(initialValue = emptyList())
    val keyEntity by viewModel.observeKey(exam.id).collectAsStateWithLifecycle(initialValue = null)
    val logs by viewModel.observeLogsForExam(exam.id).collectAsStateWithLifecycle(initialValue = emptyList())

    val learnerSheets = sheets.filter { !it.isAnswerKeySheet }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 840.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
                        Text(
                            text = "${exam.subjectName} • ${GradeLevel.fromCode(exam.gradeLevelCode).displayName}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = onRequestDelete) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Exam", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                    Text("${exam.schoolName} • ${exam.termLabel} • ${ExamType.fromCode(exam.examTypeCode).displayName}")
                    Text("Items: ${exam.totalItems} (MCQ ${exam.mcqCount} × ${exam.mcqChoicesCount} choices, T/F ${exam.tfCount})")
                    Text("Answer Key: ${if (keyEntity != null) "v${keyEntity!!.currentVersion} Ready" else "Missing"} • Generated Sheets: ${learnerSheets.size} • Scanned: ${results.size}")
                }
            }
        }

        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onGoGenerateSheets) {
                    Icon(Icons.Default.Print, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Sheets")
                }
                OutlinedButton(onClick = onGoAnswerKey) {
                    Icon(Icons.Default.Key, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Answer Key")
                }
                Button(
                    onClick = onGoScanner,
                    colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Scan")
                }
                Button(onClick = onGoReports) {
                    Icon(Icons.Default.Analytics, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Reports & Analytics")
                }
            }
        }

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
