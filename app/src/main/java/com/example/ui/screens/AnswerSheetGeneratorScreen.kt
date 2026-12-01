package com.example.ui.screens

import android.provider.OpenableColumns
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ExamEntity
import com.example.data.local.LearnerEntity
import com.example.data.model.ExamType
import com.example.data.model.GradeLevel
import com.example.data.repository.SheetGenerationResult
import com.example.domain.export.ExcelWorkbookCodec
import com.example.domain.export.ShareAndPrintHelper
import com.example.domain.omr.PdfAnswerSheetGenerator
import com.example.domain.scoring.SheetCodeGenerator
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
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AnswerSheetGeneratorScreen(
    viewModel: MainViewModel,
    initialExamId: Long,
    initialGradeCode: String = "",
    initialSection: String = "",
    onBack: () -> Unit,
    onGoCreateExam: () -> Unit,
    onGoAnswerKey: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val exams by viewModel.exams.collectAsStateWithLifecycle()
    val learners by viewModel.learners.collectAsStateWithLifecycle()

    var selectedExam by remember { mutableStateOf<ExamEntity?>(null) }
    var examDropdownExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(exams, initialExamId) {
        if (exams.isEmpty()) {
            selectedExam = null
        } else if (selectedExam == null) {
            selectedExam = if (initialExamId > 0) {
                exams.firstOrNull { it.id == initialExamId } ?: exams.first()
            } else {
                exams.first()
            }
        } else {
            val updated = exams.firstOrNull { it.id == selectedExam!!.id }
            if (updated != null) selectedExam = updated
        }
    }

    val currentExam = selectedExam
    var teacherNameInput by remember { mutableStateOf("") }
    var targetGrade by remember { mutableStateOf<GradeLevel?>(null) }
    var targetSection by remember { mutableStateOf("All") }

    LaunchedEffect(currentExam?.id, currentExam?.teacherName, settings.defaultTeacherName) {
        if (currentExam != null) {
            teacherNameInput = currentExam.teacherName.ifBlank { settings.defaultTeacherName }
            targetGrade = if (initialGradeCode.isNotBlank()) {
                GradeLevel.fromCode(initialGradeCode)
            } else {
                GradeLevel.fromCode(currentExam.gradeLevelCode)
            }
            targetSection = when {
                initialSection.isNotBlank() -> initialSection
                currentExam.section.isNotBlank() -> currentExam.section
                else -> "All"
            }
        }
    }

    val existingSheets by (if (currentExam != null) {
        viewModel.observeSheets(currentExam.id)
    } else {
        remember { kotlinx.coroutines.flow.flowOf(emptyList()) }
    }).collectAsStateWithLifecycle(initialValue = emptyList())

    var modeIsRegisteredLearners by remember { mutableStateOf(true) }
    var manualCountText by remember { mutableStateOf("30") }
    val selectedLearnerIds = remember { mutableStateListOf<Long>() }
    val preferredSequenceByLearnerId = remember { mutableStateMapOf<Long, Int>() }

    var showManualLearnerDialog by remember { mutableStateOf(false) }
    var generatedLearnerPdf by remember { mutableStateOf<File?>(null) }
    var generatedKeyPdf by remember { mutableStateOf<File?>(null) }
    var pendingSaveFile by remember { mutableStateOf<File?>(null) }
    var pendingExcelSaveFile by remember { mutableStateOf<File?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isGenerating by remember { mutableStateOf(false) }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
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
        val src = pendingExcelSaveFile
        if (uri != null && src != null) {
            val ok = ShareAndPrintHelper.copyFileToUri(context, src, uri)
            Toast.makeText(
                context,
                if (ok) "Editable Excel form saved to device" else "Failed to save Excel form",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val uploadExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val exam = currentExam ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                val fileName = context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (c.moveToFirst() && idx >= 0) c.getString(idx) else ""
                }.orEmpty()
                val mime = context.contentResolver.getType(uri).orEmpty()
                val parsed = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            ExcelWorkbookCodec.parseLearnerFormEntriesFromStream(
                                inputStream = stream,
                                fileNameOrMime = "$fileName $mime",
                                fallbackGradeCode = exam.gradeLevelCode
                            )
                        }.orEmpty()
                    }.getOrDefault(emptyList())
                }
                if (parsed.isEmpty()) {
                    Toast.makeText(
                        context,
                        "No learner names found in the uploaded file. Please encode at least one Complete Name.",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    val (importedLearners, seqMap) = viewModel.importLearnerFormEntries(parsed)
                    modeIsRegisteredLearners = true
                    targetGrade = null
                    targetSection = "All"
                    importedLearners.forEach { learner ->
                        if (!selectedLearnerIds.contains(learner.id)) {
                            selectedLearnerIds.add(learner.id)
                        }
                    }
                    preferredSequenceByLearnerId.putAll(seqMap)
                    statusMessage = "Uploaded ${importedLearners.size} learners from Excel. Ready to generate answer sheets."
                    Toast.makeText(
                        context,
                        "Loaded ${importedLearners.size} learners from Excel!",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    suspend fun ensureExamWithTeacher(exam: ExamEntity): ExamEntity {
        val cleanTeacher = teacherNameInput.trim()
        return if (cleanTeacher != exam.teacherName) {
            viewModel.updateExamTeacherName(exam.id, cleanTeacher) ?: exam.copy(teacherName = cleanTeacher)
        } else {
            exam
        }
    }

    Scaffold(
        topBar = {
            SchoolTopBar(
                title = "Generate Answer Sheets",
                subtitle = "Excel form, learner encoding & A4 printable PDFs",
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
                        icon = Icons.Default.PictureAsPdf,
                        title = "No Examinations Created Yet",
                        message = "Create an examination with complete subject, grade, term, and item settings before generating answer sheets.",
                        actionLabel = "Create New Examination",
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
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    SectionHeader(
                        title = "1. Examination & Teacher Details",
                        subtitle = "Codes follow SUBJECT+GRADE_TERM+TYPE_NNN"
                    )

                    ExposedDropdownMenuBox(
                        expanded = examDropdownExpanded,
                        onExpandedChange = { examDropdownExpanded = !examDropdownExpanded }
                    ) {
                        val label = currentExam?.let {
                            "${it.subjectName} • ${GradeLevel.fromCode(it.gradeLevelCode).displayName} • ${it.termLabel} ${it.examTypeCode} (${it.totalItems} items)"
                        } ?: "Select Examination"
                        OutlinedTextField(
                            value = label,
                            onValueChange = {},
                            readOnly = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = examDropdownExpanded) },
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = examDropdownExpanded,
                            onDismissRequest = { examDropdownExpanded = false }
                        ) {
                            exams.forEach { exam ->
                                DropdownMenuItem(
                                    text = {
                                        Text("${exam.subjectName} • ${GradeLevel.fromCode(exam.gradeLevelCode).displayName} • ${exam.termLabel} ${exam.examTypeCode}")
                                    },
                                    onClick = {
                                        selectedExam = exam
                                        selectedLearnerIds.clear()
                                        preferredSequenceByLearnerId.clear()
                                        generatedLearnerPdf = null
                                        generatedKeyPdf = null
                                        examDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    if (currentExam != null) {
                        OutlinedTextField(
                            value = teacherNameInput,
                            onValueChange = { teacherNameInput = it },
                            label = { Text("Teacher Name (Printed on Answer Sheets)") },
                            placeholder = { Text("e.g., Maria C. Santos") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sheet_gen_teacher_input")
                        )

                        // Step 2: Editable Excel Form & Messenger Workflow
                        SectionHeader(
                            title = "2. Editable Excel Form & Messenger",
                            subtitle = "Download or send the pre-formatted Excel form via Messenger, then upload it back"
                        )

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
                                val sampleCode = SheetCodeGenerator.generateLearnerSheetCode(
                                    subjectCode = currentExam.subjectCode,
                                    gradeLevel = GradeLevel.fromCode(currentExam.gradeLevelCode),
                                    termLabel = currentExam.termLabel,
                                    examType = ExamType.fromCode(currentExam.examTypeCode),
                                    learnerSequenceNumber = 1
                                )
                                Text(
                                    text = "Format: ${sampleCode.substringBeforeLast("_")}_001, 002, 003... • Includes School, Teacher, Subject, Grade & Test Type",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                val effectiveExam = ensureExamWithTeacher(currentExam)
                                                selectedExam = effectiveExam
                                                val xlsxFile = withContext(Dispatchers.IO) {
                                                    ExcelWorkbookCodec.generateEditableLearnerFormXlsx(
                                                        context = context,
                                                        exam = effectiveExam,
                                                        existingLearners = learners,
                                                        targetGradeCode = targetGrade?.code ?: effectiveExam.gradeLevelCode,
                                                        targetSection = if (targetSection == "All") "" else targetSection
                                                    )
                                                }
                                                ShareAndPrintHelper.shareFileViaMessenger(
                                                    context = context,
                                                    file = xlsxFile,
                                                    mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                    chooserTitle = "Send Editable Excel Form via Messenger"
                                                )
                                                statusMessage = "Generated ${xlsxFile.name} and opened Messenger for encoding/uploading."
                                            }
                                        },
                                        modifier = Modifier.testTag("request_excel_messenger_sheet_button"),
                                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                                    ) {
                                        Icon(Icons.Default.Send, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Request Excel & Open Messenger")
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                val effectiveExam = ensureExamWithTeacher(currentExam)
                                                selectedExam = effectiveExam
                                                val xlsxFile = withContext(Dispatchers.IO) {
                                                    ExcelWorkbookCodec.generateEditableLearnerFormXlsx(
                                                        context = context,
                                                        exam = effectiveExam,
                                                        existingLearners = learners,
                                                        targetGradeCode = targetGrade?.code ?: effectiveExam.gradeLevelCode,
                                                        targetSection = if (targetSection == "All") "" else targetSection
                                                    )
                                                }
                                                pendingExcelSaveFile = xlsxFile
                                                saveExcelLauncher.launch(xlsxFile.name)
                                            }
                                        },
                                        modifier = Modifier.testTag("download_excel_form_button")
                                    ) {
                                        Icon(Icons.Default.TableChart, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Download Editable Excel")
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            uploadExcelLauncher.launch(
                                                arrayOf(
                                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                    "text/csv",
                                                    "text/comma-separated-values",
                                                    "*/*"
                                                )
                                            )
                                        },
                                        modifier = Modifier.testTag("upload_excel_form_button")
                                    ) {
                                        Icon(Icons.Default.UploadFile, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Upload Filled Excel / CSV")
                                    }
                                }
                            }
                        }

                        // Step 3: Encode Manually or Select Learners / Sheet Count
                        SectionHeader(
                            title = "3. Learners for Answer Sheets",
                            subtitle = "Encode learners manually in the app, select uploaded learners, or generate numbered sheets"
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = modeIsRegisteredLearners,
                                onClick = { modeIsRegisteredLearners = true },
                                label = { Text("From Learner List (${learners.size})") }
                            )
                            FilterChip(
                                selected = !modeIsRegisteredLearners,
                                onClick = { modeIsRegisteredLearners = false },
                                label = { Text("Numbered Sheets Only") }
                            )
                            OutlinedButton(
                                onClick = { showManualLearnerDialog = true },
                                modifier = Modifier.testTag("encode_learner_manually_button")
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Encode Learner Manually")
                            }
                        }

                        if (modeIsRegisteredLearners) {
                            val sectionsForTargetGrade = remember(learners, settings.classSections, exams, targetGrade) {
                                val gCode = targetGrade?.code
                                val combined = (
                                    settings.classSections.filter { gCode == null || it.gradeLevelCode == gCode }.map { it.sectionName.trim() } +
                                        learners.filter { gCode == null || it.gradeLevelCode == gCode }.map { it.section.trim() } +
                                        exams.filter { gCode == null || it.gradeLevelCode == gCode }.map { it.section.trim() }
                                    )
                                    .filter { it.isNotBlank() }
                                    .distinctBy { it.lowercase(Locale.US) }
                                    .sorted()
                                listOf("All") + combined
                            }

                            val matchingLearners = remember(learners, targetGrade, targetSection) {
                                learners.filter { l ->
                                    val matchG = targetGrade == null || l.gradeLevelCode == targetGrade!!.code
                                    val matchS = targetSection == "All" || l.section.equals(targetSection, ignoreCase = true)
                                    matchG && matchS
                                }
                            }

                            LaunchedEffect(targetGrade, targetSection, matchingLearners.size) {
                                if (selectedLearnerIds.isEmpty() && matchingLearners.isNotEmpty()) {
                                    selectedLearnerIds.addAll(matchingLearners.map { it.id })
                                }
                            }

                            Text("Select Grade Level to Give Exam", style = MaterialTheme.typography.labelLarge)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilterChip(
                                    selected = targetGrade == null,
                                    onClick = {
                                        targetGrade = null
                                        targetSection = "All"
                                        selectedLearnerIds.clear()
                                    },
                                    label = { Text("All Grades (${learners.size})") }
                                )
                                GradeLevel.entries.forEach { g ->
                                    val count = learners.count { it.gradeLevelCode == g.code }
                                    FilterChip(
                                        selected = targetGrade == g,
                                        onClick = {
                                            targetGrade = g
                                            targetSection = "All"
                                            selectedLearnerIds.clear()
                                            selectedLearnerIds.addAll(learners.filter { it.gradeLevelCode == g.code }.map { it.id })
                                        },
                                        label = { Text(if (count > 0) "${g.displayName} ($count)" else g.displayName) }
                                    )
                                }
                            }

                            if (sectionsForTargetGrade.size > 1) {
                                Text("Select Section", style = MaterialTheme.typography.labelLarge)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    sectionsForTargetGrade.forEach { sec ->
                                        val secCount = if (sec == "All") {
                                            learners.count { targetGrade == null || it.gradeLevelCode == targetGrade!!.code }
                                        } else {
                                            learners.count {
                                                (targetGrade == null || it.gradeLevelCode == targetGrade!!.code) &&
                                                    it.section.equals(sec, ignoreCase = true)
                                            }
                                        }
                                        FilterChip(
                                            selected = targetSection == sec,
                                            onClick = {
                                                targetSection = sec
                                                selectedLearnerIds.clear()
                                                selectedLearnerIds.addAll(
                                                    learners.filter { l ->
                                                        (targetGrade == null || l.gradeLevelCode == targetGrade!!.code) &&
                                                            (sec == "All" || l.section.equals(sec, ignoreCase = true))
                                                    }.map { it.id }
                                                )
                                            },
                                            label = { Text(if (sec == "All") "All Sections ($secCount)" else "Sec. $sec ($secCount)") }
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${selectedLearnerIds.size} of ${matchingLearners.size} learner(s) selected",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SchoolGreen
                                )
                                Row {
                                    TextButton(onClick = {
                                        selectedLearnerIds.clear()
                                        selectedLearnerIds.addAll(matchingLearners.map { it.id })
                                    }) { Text("Select All") }
                                    TextButton(onClick = { selectedLearnerIds.clear() }) { Text("Clear") }
                                }
                            }

                            if (matchingLearners.isEmpty()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "No learners listed for this grade/section yet. Tap 'Encode Learner Manually', upload a filled Excel form, or switch to 'Numbered Sheets Only'.",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            } else {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        matchingLearners.forEach { learner ->
                                            val checked = selectedLearnerIds.contains(learner.id)
                                            val assignedSeq = preferredSequenceByLearnerId[learner.id]
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        if (checked) selectedLearnerIds.remove(learner.id)
                                                        else selectedLearnerIds.add(learner.id)
                                                    }
                                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Checkbox(
                                                    checked = checked,
                                                    onCheckedChange = { isChecked ->
                                                        if (isChecked) {
                                                            if (!selectedLearnerIds.contains(learner.id)) selectedLearnerIds.add(learner.id)
                                                        } else selectedLearnerIds.remove(learner.id)
                                                    }
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(learner.fullName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                                    Text(
                                                        "${GradeLevel.fromCode(learner.gradeLevelCode).displayName} ${learner.section}".trim(),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                if (assignedSeq != null) {
                                                    Text(
                                                        text = "#${String.format(Locale.US, "%03d", assignedSeq)}",
                                                        fontFamily = MonoFontFamily,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = NavyPrimary,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = manualCountText,
                                onValueChange = { if (it.all { c -> c.isDigit() } && it.length <= 3) manualCountText = it },
                                label = { Text("Number of Learner Answer Sheets (e.g., 30)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("input_sheet_count")
                            )
                        }

                        Button(
                            onClick = {
                                scope.launch {
                                    isGenerating = true
                                    statusMessage = null
                                    val effectiveExam = ensureExamWithTeacher(currentExam)
                                    selectedExam = effectiveExam
                                    val chosenLearners = if (modeIsRegisteredLearners) {
                                        learners.filter { selectedLearnerIds.contains(it.id) }
                                    } else emptyList()
                                    val count = if (!modeIsRegisteredLearners) {
                                        manualCountText.toIntOrNull()?.coerceIn(1, 200) ?: 0
                                    } else 0

                                    when (
                                        val res = viewModel.generateSheets(
                                            exam = effectiveExam,
                                            selectedLearners = chosenLearners,
                                            unassignedCount = count,
                                            preferredSequenceByLearnerId = preferredSequenceByLearnerId.toMap()
                                        )
                                    ) {
                                        is SheetGenerationResult.Error -> {
                                            statusMessage = res.message
                                        }
                                        is SheetGenerationResult.Success -> {
                                            val learnerFile = withContext(Dispatchers.IO) {
                                                PdfAnswerSheetGenerator.generatePdf(
                                                    context = context,
                                                    exam = effectiveExam,
                                                    sheets = res.learnerSheets,
                                                    fileName = "AnswerSheets_${effectiveExam.subjectCode}_G${effectiveExam.gradeLevelCode}_${effectiveExam.examTypeCode}.pdf"
                                                )
                                            }
                                            val keyFile = withContext(Dispatchers.IO) {
                                                PdfAnswerSheetGenerator.generatePdf(
                                                    context = context,
                                                    exam = effectiveExam,
                                                    sheets = listOf(res.answerKeySheet),
                                                    fileName = "AnswerKeySheet_AS_KEY_${effectiveExam.subjectCode}_G${effectiveExam.gradeLevelCode}_${effectiveExam.examTypeCode}.pdf"
                                                )
                                            }
                                            generatedLearnerPdf = learnerFile
                                            generatedKeyPdf = keyFile
                                            statusMessage = "Generated ${res.learnerSheets.size} learner answer sheets (with learner & teacher details) + 1 AS_KEY sheet."
                                        }
                                    }
                                    isGenerating = false
                                }
                            },
                            enabled = !isGenerating,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("generate_pdfs_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen)
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (isGenerating) "Generating A4 PDFs..." else "Generate Learner Sheets & AS_KEY PDF")
                        }

                        if (statusMessage != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialTheme.shapes.medium,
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

                        // Export Actions for Learner Sheets PDF
                        generatedLearnerPdf?.let { pdfFile ->
                            PdfActionCard(
                                title = "Learner Answer Sheets PDF",
                                subtitle = pdfFile.name,
                                onOpen = { ShareAndPrintHelper.openFile(context, pdfFile, "application/pdf") },
                                onSave = {
                                    pendingSaveFile = pdfFile
                                    saveDocumentLauncher.launch(pdfFile.name)
                                },
                                onPrint = { ShareAndPrintHelper.printPdfFile(context, pdfFile, pdfFile.nameWithoutExtension) },
                                onShare = { ShareAndPrintHelper.shareFile(context, pdfFile, "application/pdf", "Share Learner Answer Sheets") }
                            )
                        }

                        // Export Actions for AS_KEY Sheet PDF
                        generatedKeyPdf?.let { keyFile ->
                            PdfActionCard(
                                title = "Official Answer Key Sheet (AS_KEY)",
                                subtitle = keyFile.name,
                                onOpen = { ShareAndPrintHelper.openFile(context, keyFile, "application/pdf") },
                                onSave = {
                                    pendingSaveFile = keyFile
                                    saveDocumentLauncher.launch(keyFile.name)
                                },
                                onPrint = { ShareAndPrintHelper.printPdfFile(context, keyFile, keyFile.nameWithoutExtension) },
                                onShare = { ShareAndPrintHelper.shareFile(context, keyFile, "application/pdf", "Share AS_KEY Sheet") }
                            )
                        }

                        // Generated Sheet Codes List
                        if (existingSheets.isNotEmpty()) {
                            SectionHeader(
                                title = "Generated Sheet Codes (${existingSheets.size})",
                                subtitle = "Registered codes for this examination"
                            )
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    existingSheets.take(35).forEach { s ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = s.sheetCode,
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                color = if (s.isAnswerKeySheet) SchoolGreen else NavyPrimary,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            Text(
                                                text = s.learnerNameSnapshot,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (existingSheets.size > 35) {
                                        Text(
                                            text = "... and ${existingSheets.size - 35} more codes",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { onGoAnswerKey(currentExam.id) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Proceed to Answer Key Setup")
                        }
                    }
                }
            }
        }
    }

    if (showManualLearnerDialog && currentExam != null) {
        ManualLearnerEncodeDialog(
            defaultGrade = GradeLevel.fromCode(currentExam.gradeLevelCode),
            defaultSection = currentExam.section,
            onDismiss = { showManualLearnerDialog = false },
            onSave = { name, grade, section, lrn, uniqueNumber ->
                scope.launch {
                    val newId = viewModel.saveLearner(
                        LearnerEntity(
                            fullName = name.trim(),
                            gradeLevelCode = grade.code,
                            section = section.trim(),
                            learnerNumberId = lrn.trim()
                        )
                    )
                    modeIsRegisteredLearners = true
                    if (!selectedLearnerIds.contains(newId)) {
                        selectedLearnerIds.add(newId)
                    }
                    if (uniqueNumber != null && uniqueNumber >= 1) {
                        preferredSequenceByLearnerId[newId] = uniqueNumber
                    }
                    showManualLearnerDialog = false
                    Toast.makeText(context, "Added & selected ${name.trim()}", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManualLearnerEncodeDialog(
    defaultGrade: GradeLevel,
    defaultSection: String,
    onDismiss: () -> Unit,
    onSave: (name: String, grade: GradeLevel, section: String, lrn: String, uniqueNumber: Int?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var grade by remember { mutableStateOf(defaultGrade) }
    var section by remember { mutableStateOf(defaultSection) }
    var lrn by remember { mutableStateOf("") }
    var uniqueNumText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Encode Learner") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Learner Complete Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = uniqueNumText,
                    onValueChange = { if (it.all { c -> c.isDigit() } && it.length <= 3) uniqueNumText = it },
                    label = { Text("Unique Number (Optional, e.g., 001)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = section,
                    onValueChange = { section = it },
                    label = { Text("Section") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = lrn,
                    onValueChange = { lrn = it },
                    label = { Text("Learner ID / LRN (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Grade Level", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GradeLevel.entries.forEach { g ->
                        FilterChip(
                            selected = grade == g,
                            onClick = { grade = g },
                            label = { Text(g.displayName) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val seq = uniqueNumText.toIntOrNull()?.takeIf { it >= 1 }
                    onSave(name, grade, section, lrn, seq)
                },
                enabled = name.isNotBlank()
            ) {
                Text("Add Learner")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PdfActionCard(
    title: String,
    subtitle: String,
    onOpen: () -> Unit,
    onSave: () -> Unit,
    onPrint: () -> Unit,
    onShare: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onOpen) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Preview")
                }
                OutlinedButton(onClick = onSave) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Save PDF")
                }
                OutlinedButton(onClick = onPrint) {
                    Icon(Icons.Default.Print, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Print")
                }
                Button(onClick = onShare) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Share")
                }
            }
        }
    }
}
