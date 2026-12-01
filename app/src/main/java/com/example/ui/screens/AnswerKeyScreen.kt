package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ExamEntity
import com.example.data.model.ExamType
import com.example.data.model.GradeLevel
import com.example.domain.omr.OmrSheetLayout
import com.example.domain.scoring.ScoringEngine
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SchoolTopBar
import com.example.ui.components.SectionHeader
import com.example.ui.theme.SchoolGreen
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AnswerKeyScreen(
    viewModel: MainViewModel,
    initialExamId: Long,
    onBack: () -> Unit,
    onGoCreateExam: () -> Unit,
    onScanAsKey: (Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    val exams by viewModel.exams.collectAsStateWithLifecycle()

    var selectedSubjectFilter by remember { mutableStateOf("All") }
    var selectedExam by remember { mutableStateOf<ExamEntity?>(null) }
    var examDropdownExpanded by remember { mutableStateOf(false) }

    val filteredExams = remember(exams, selectedSubjectFilter) {
        if (selectedSubjectFilter == "All") exams
        else exams.filter { it.subjectName == selectedSubjectFilter }
    }

    LaunchedEffect(exams, initialExamId) {
        if (selectedExam == null && exams.isNotEmpty()) {
            selectedExam = if (initialExamId > 0) {
                exams.firstOrNull { it.id == initialExamId } ?: exams.first()
            } else exams.first()
        }
    }

    val currentExam = selectedExam
    val savedKey by (if (currentExam != null) {
        viewModel.observeKey(currentExam.id)
    } else {
        remember { kotlinx.coroutines.flow.flowOf(null) }
    }).collectAsStateWithLifecycle(initialValue = null)

    val versions by (if (currentExam != null) {
        viewModel.observeKeyVersions(currentExam.id)
    } else {
        remember { kotlinx.coroutines.flow.flowOf(emptyList()) }
    }).collectAsStateWithLifecycle(initialValue = emptyList())

    val existingResults by (if (currentExam != null) {
        viewModel.observeResultsForExam(currentExam.id)
    } else {
        remember { kotlinx.coroutines.flow.flowOf(emptyList()) }
    }).collectAsStateWithLifecycle(initialValue = emptyList())

    val editableAnswers = remember { mutableStateMapOf<Int, String>() }
    var revisionNote by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showRescoreConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(currentExam?.id, savedKey?.answersJson) {
        editableAnswers.clear()
        val decoded = savedKey?.let { ScoringEngine.decodeKeyMap(it.answersJson) }.orEmpty()
        editableAnswers.putAll(decoded)
    }

    Scaffold(
        topBar = {
            SchoolTopBar(
                title = "Answer Key Management",
                subtitle = "Encode manually or scan AS_KEY sheet",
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
            if (exams.isEmpty()) {
                Box(modifier = Modifier.padding(16.dp)) {
                    EmptyStateCard(
                        icon = Icons.Default.Key,
                        title = "No Examinations Available",
                        message = "Create an examination first so you can encode or scan its official answer key.",
                        actionLabel = "Create Examination",
                        onAction = onGoCreateExam
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Subject organization chips
                    val subjects = listOf("All") + exams.map { it.subjectName }.distinct()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        subjects.forEach { subj ->
                            FilterChip(
                                selected = selectedSubjectFilter == subj,
                                onClick = {
                                    selectedSubjectFilter = subj
                                    val firstMatch = if (subj == "All") exams.firstOrNull()
                                    else exams.firstOrNull { it.subjectName == subj }
                                    if (firstMatch != null) selectedExam = firstMatch
                                },
                                label = { Text(subj) }
                            )
                        }
                    }

                    // Exam selector
                    ExposedDropdownMenuBox(
                        expanded = examDropdownExpanded,
                        onExpandedChange = { examDropdownExpanded = !examDropdownExpanded }
                    ) {
                        val examText = currentExam?.let {
                            "${it.subjectName} • ${GradeLevel.fromCode(it.gradeLevelCode).displayName} • ${it.termLabel} ${ExamType.fromCode(it.examTypeCode).code}"
                        } ?: "Select Examination"
                        OutlinedTextField(
                            value = examText,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Examination (Subject • Grade • Term • Type)") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = examDropdownExpanded) },
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = examDropdownExpanded,
                            onDismissRequest = { examDropdownExpanded = false }
                        ) {
                            filteredExams.forEach { exam ->
                                DropdownMenuItem(
                                    text = {
                                        Text("${exam.subjectName} • ${GradeLevel.fromCode(exam.gradeLevelCode).displayName} • ${exam.termLabel} ${exam.examTypeCode}")
                                    },
                                    onClick = {
                                        selectedExam = exam
                                        statusMessage = null
                                        examDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    if (currentExam != null) {
                        // Scan AS_KEY action
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (savedKey != null) "Answer Key v${savedKey!!.currentVersion} Saved (${editableAnswers.size}/${currentExam.totalItems})"
                                        else "No Answer Key Saved Yet",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "You can shade the AS_KEY sheet and scan it with your camera, or tap answers below.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = { onScanAsKey(currentExam.id) },
                                    modifier = Modifier.testTag("scan_as_key_button")
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Scan AS_KEY")
                                }
                            }
                        }

                        if (statusMessage != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = statusMessage!!,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        // Rescore existing results banner when key is updated
                        if (savedKey != null && existingResults.isNotEmpty()) {
                            val outdatedCount = existingResults.count { it.keyVersionUsed < savedKey!!.currentVersion }
                            if (outdatedCount > 0) {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "$outdatedCount scanned sheet(s) were scored using an earlier key version.",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Original scores remain preserved. Tap Rescore to explicitly recompute scores using Answer Key v${savedKey!!.currentVersion} and log the revision.",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Button(
                                            onClick = { showRescoreConfirm = true },
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
                                        ) {
                                            Icon(Icons.Default.Refresh, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Rescore Scanned Examinations")
                                        }
                                    }
                                }
                            }
                        }

                        SectionHeader(
                            title = "Manual Answer Key Editor",
                            subtitle = "MCQ: Items 1–${currentExam.mcqCount}" +
                                if (currentExam.tfCount > 0) " • T/F: Items ${currentExam.mcqCount + 1}–${currentExam.totalItems}" else ""
                        )

                        val mcqChoices = OmrSheetLayout.mcqLabels(currentExam.mcqChoicesCount)
                        val tfChoices = OmrSheetLayout.tfLabels()

                        (1..currentExam.totalItems).forEach { itemNo ->
                            val isMcq = itemNo <= currentExam.mcqCount
                            val choices = if (isMcq) mcqChoices else tfChoices
                            val currentVal = editableAnswers[itemNo]
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Item $itemNo",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.width(72.dp)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        choices.forEach { opt ->
                                            FilterChip(
                                                selected = currentVal == opt,
                                                onClick = { editableAnswers[itemNo] = opt },
                                                label = { Text(opt) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (savedKey != null) {
                            OutlinedTextField(
                                value = revisionNote,
                                onValueChange = { revisionNote = it },
                                label = { Text("Revision Note (e.g., Corrected item #14 per consensus)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        val isComplete = editableAnswers.size == currentExam.totalItems
                        Button(
                            onClick = {
                                if (!isComplete) {
                                    statusMessage = "Please complete all ${currentExam.totalItems} items (${editableAnswers.size}/${currentExam.totalItems} filled)."
                                    return@Button
                                }
                                scope.launch {
                                    val ver = viewModel.saveAnswerKey(
                                        exam = currentExam,
                                        answers = editableAnswers.toMap(),
                                        source = "Manual Entry",
                                        revisionNote = revisionNote
                                    )
                                    revisionNote = ""
                                    statusMessage = "Saved Answer Key Version v$ver (${currentExam.totalItems} items validated)."
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("save_answer_key_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen)
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (savedKey == null) "Save Answer Key (${editableAnswers.size}/${currentExam.totalItems})"
                                else "Save as New Key Version (${editableAnswers.size}/${currentExam.totalItems})"
                            )
                        }

                        // Previous Versions History
                        if (versions.isNotEmpty()) {
                            SectionHeader(
                                title = "Answer Key Version History",
                                subtitle = "All key revisions are preserved with timestamps"
                            )
                            versions.forEach { ver ->
                                val dt = SimpleDateFormat("MMM dd, yyyy hh:mm a", Locale.US).format(Date(ver.createdAtMillis))
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                "Version v${ver.versionNumber} (${ver.source})",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(dt, style = MaterialTheme.typography.labelSmall)
                                        }
                                        Text(ver.revisionNote, style = MaterialTheme.typography.bodySmall)
                                        OutlinedButton(onClick = {
                                            val restored = ScoringEngine.decodeKeyMap(ver.answersJson)
                                            editableAnswers.clear()
                                            editableAnswers.putAll(restored)
                                            statusMessage = "Loaded v${ver.versionNumber} into editor. Tap Save to apply."
                                        }) {
                                            Icon(Icons.Default.History, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Load v${ver.versionNumber} into Editor")
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    }

    if (showRescoreConfirm && currentExam != null) {
        ConfirmActionDialog(
            title = "Rescore Scanned Examinations?",
            message = "This will recalculate scores for all ${existingResults.size} scanned learner sheets using the latest Answer Key v${savedKey?.currentVersion}. Original first-scan scores will remain recorded in history.",
            confirmLabel = "Rescore Now",
            onConfirm = {
                showRescoreConfirm = false
                scope.launch {
                    val count = viewModel.rescoreExam(currentExam)
                    statusMessage = "Rescored $count learner sheets using Answer Key v${savedKey?.currentVersion}."
                }
            },
            onDismiss = { showRescoreConfirm = false }
        )
    }
}
