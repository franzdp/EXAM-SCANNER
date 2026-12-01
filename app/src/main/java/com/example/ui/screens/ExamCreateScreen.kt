package com.example.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.model.ExamType
import com.example.data.model.GradeLevel
import com.example.data.model.SheetLayoutType
import com.example.data.model.SubjectConfig
import com.example.domain.export.ExcelWorkbookCodec
import com.example.domain.export.ShareAndPrintHelper
import com.example.domain.scoring.SheetCodeGenerator
import com.example.ui.components.SchoolTopBar
import com.example.ui.components.SectionHeader
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SchoolGreen
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExamCreateScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onExamCreated: (Long) -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val learners by viewModel.learners.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var schoolName by remember { mutableStateOf(settings.schoolName) }
    var teacherName by remember { mutableStateOf(settings.defaultTeacherName) }
    var selectedSubject by remember { mutableStateOf(settings.customSubjects.firstOrNull() ?: SubjectConfig("Science", "SCI")) }
    var selectedGrade by remember { mutableStateOf(GradeLevel.fromCode(settings.defaultGradeLevelCode)) }
    var sectionText by remember { mutableStateOf("") }
    var termLabel by remember { mutableStateOf("Term 1") }
    var selectedExamType by remember { mutableStateOf(ExamType.ST2) }
    var mcqCountText by remember { mutableStateOf("30") }
    var tfCountText by remember { mutableStateOf("10") }
    var mcqChoicesCount by remember { mutableIntStateOf(settings.defaultMcqChoicesCount) }
    var layoutType by remember { mutableStateOf(settings.defaultLayoutType) }
    var validationError by remember { mutableStateOf<String?>(null) }

    var showCustomSubjectDialog by remember { mutableStateOf(false) }

    LaunchedEffect(settings.schoolName, settings.defaultTeacherName) {
        if (schoolName.isBlank()) schoolName = settings.schoolName
        if (teacherName.isBlank() && settings.defaultTeacherName.isNotBlank()) {
            teacherName = settings.defaultTeacherName
        }
    }

    val mcqCount = mcqCountText.toIntOrNull()?.coerceIn(0, 100) ?: 0
    val tfCount = tfCountText.toIntOrNull()?.coerceIn(0, 60) ?: 0
    val totalItems = mcqCount + tfCount

    val previewCode = SheetCodeGenerator.generateLearnerSheetCode(
        subjectCode = selectedSubject.code,
        gradeLevel = selectedGrade,
        termLabel = termLabel,
        examType = selectedExamType,
        learnerSequenceNumber = 1
    )

    Scaffold(
        topBar = {
            SchoolTopBar(
                title = "Create Examination",
                subtitle = "Configure items, choices & sheet code",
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                SectionHeader(
                    title = "1. Examination Details",
                    subtitle = "All required fields must be valid before generating sheets"
                )

                OutlinedTextField(
                    value = schoolName,
                    onValueChange = { schoolName = it; validationError = null },
                    label = { Text("School Name *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_school_name")
                )

                OutlinedTextField(
                    value = teacherName,
                    onValueChange = { teacherName = it; validationError = null },
                    label = { Text("Teacher Name * (Printed on Answer Sheets)") },
                    placeholder = { Text("e.g., Maria C. Santos") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_teacher_name")
                )

                // Subject Selection
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Subject *", style = MaterialTheme.typography.titleSmall)
                        OutlinedButton(onClick = { showCustomSubjectDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Custom Subject")
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        settings.customSubjects.forEach { subj ->
                            val isSelected = selectedSubject.name.equals(subj.name, ignoreCase = true)
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedSubject = subj; validationError = null },
                                label = { Text("${subj.name} (${subj.code})") },
                                leadingIcon = if (isSelected) {
                                    { Icon(Icons.Default.Check, contentDescription = null) }
                                } else null
                            )
                        }
                    }
                }

                // Grade Level
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Grade Level *", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GradeLevel.entries.forEach { grade ->
                            FilterChip(
                                selected = selectedGrade == grade,
                                onClick = { selectedGrade = grade },
                                label = { Text(grade.displayName) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = sectionText,
                    onValueChange = { sectionText = it },
                    label = { Text("Section (Optional, e.g., Rizal)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Term
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Term *", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Term 1", "Term 2", "Term 3", "Term 4").forEach { term ->
                            FilterChip(
                                selected = termLabel == term,
                                onClick = { termLabel = term; validationError = null },
                                label = { Text(term) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = termLabel,
                        onValueChange = { termLabel = it; validationError = null },
                        label = { Text("Custom Term Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Examination Type
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Examination Type *", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExamType.entries.forEach { type ->
                            FilterChip(
                                selected = selectedExamType == type,
                                onClick = { selectedExamType = type },
                                label = { Text("${type.displayName} (${type.code})") }
                            )
                        }
                    }
                }

                SectionHeader(
                    title = "2. Test Configuration",
                    subtitle = "Specify item counts per test type (Total up to 120 items per A4 sheet)"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = mcqCountText,
                        onValueChange = { v ->
                            if (v.all { it.isDigit() } && v.length <= 3) {
                                mcqCountText = v
                                validationError = null
                            }
                        },
                        label = { Text("Multiple Choice") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_mcq_count")
                    )
                    OutlinedTextField(
                        value = tfCountText,
                        onValueChange = { v ->
                            if (v.all { it.isDigit() } && v.length <= 2) {
                                tfCountText = v
                                validationError = null
                            }
                        },
                        label = { Text("True or False") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_tf_count")
                    )
                }

                // MCQ Choices count
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Multiple-Choice Options", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            3 to "3 Choices (A–C)",
                            4 to "4 Choices (A–D)",
                            5 to "5 Choices (A–E)"
                        ).forEach { (count, label) ->
                            FilterChip(
                                selected = mcqChoicesCount == count,
                                onClick = { mcqChoicesCount = count },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                // Sheet Layout
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Answer Sheet Bubble Size", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SheetLayoutType.entries.forEach { lt ->
                            FilterChip(
                                selected = layoutType == lt,
                                onClick = { layoutType = lt },
                                label = { Text(lt.displayName) }
                            )
                        }
                    }
                }

                // Automatic Summary & Code Preview
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Multiple Choice:", style = MaterialTheme.typography.bodyMedium)
                            Text("$mcqCount items (1–$mcqCount)", fontWeight = FontWeight.SemiBold)
                        }
                        if (tfCount > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("True or False:", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "$tfCount items (${mcqCount + 1}–$totalItems)",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Total Examination Items:",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "$totalItems",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = SchoolGreen
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Sample Sheet Code: $previewCode",
                            style = MaterialTheme.typography.labelLarge,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (validationError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = validationError!!,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                fun validateFields(): Boolean {
                    val error = when {
                        schoolName.isBlank() -> "Please enter the School Name."
                        teacherName.isBlank() -> "Please enter the Teacher Name to print on answer sheets."
                        selectedSubject.name.isBlank() -> "Please choose a Subject."
                        termLabel.isBlank() -> "Please specify the Term."
                        totalItems <= 0 -> "Total items must be at least 1."
                        totalItems > 120 -> "Maximum 120 items fit on a single standardized A4 sheet."
                        else -> null
                    }
                    validationError = error
                    return error == null
                }

                suspend fun persistExam(): Long {
                    val cleanTeacher = teacherName.trim()
                    if (settings.defaultTeacherName.isBlank() && cleanTeacher.isNotBlank()) {
                        viewModel.updateSettings(settings.copy(defaultTeacherName = cleanTeacher))
                    }
                    return viewModel.createExam(
                        schoolName = schoolName,
                        teacherName = cleanTeacher,
                        subjectName = selectedSubject.name,
                        subjectCode = selectedSubject.code,
                        gradeLevel = selectedGrade,
                        section = sectionText,
                        termLabel = termLabel,
                        examType = selectedExamType,
                        mcqCount = mcqCount,
                        mcqChoicesCount = mcqChoicesCount,
                        tfCount = tfCount,
                        layoutType = layoutType,
                        examDateMillis = System.currentTimeMillis()
                    )
                }

                OutlinedButton(
                    onClick = {
                        if (validateFields()) {
                            scope.launch {
                                val newId = persistExam()
                                val createdExam = viewModel.repository.getExamById(newId)
                                if (createdExam != null) {
                                    val xlsxFile = withContext(Dispatchers.IO) {
                                        ExcelWorkbookCodec.generateEditableLearnerFormXlsx(
                                            context = context,
                                            exam = createdExam,
                                            existingLearners = learners
                                        )
                                    }
                                    ShareAndPrintHelper.shareFileViaMessenger(
                                        context = context,
                                        file = xlsxFile,
                                        mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        chooserTitle = "Send Editable Learner Form via Messenger"
                                    )
                                    Toast.makeText(
                                        context,
                                        "Generated editable Excel form: ${xlsxFile.name}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                                onExamCreated(newId)
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("request_excel_messenger_button")
                ) {
                    Icon(Icons.Default.Send, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Request Excel Form & Open Messenger")
                }

                Button(
                    onClick = {
                        if (validateFields()) {
                            scope.launch {
                                val newId = persistExam()
                                onExamCreated(newId)
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("save_exam_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen)
                ) {
                    Icon(Icons.Default.Description, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save Exam & Encode / Upload Learners", style = MaterialTheme.typography.titleMedium)
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showCustomSubjectDialog) {
        CustomSubjectDialog(
            onAdd = { name, code ->
                val cleanCode = code.ifBlank {
                    SheetCodeGenerator.resolveSubjectCode(name, settings.customSubjects)
                }
                val newSubj = SubjectConfig(name.trim(), cleanCode.uppercase())
                selectedSubject = newSubj
                val updatedList = (settings.customSubjects + newSubj).distinctBy { it.name.lowercase() }
                scope.launch {
                    viewModel.updateSettings(settings.copy(customSubjects = updatedList))
                }
                showCustomSubjectDialog = false
            },
            onDismiss = { showCustomSubjectDialog = false }
        )
    }
}

@Composable
private fun CustomSubjectDialog(
    onAdd: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Custom Subject") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Subject Name (e.g., Mother Tongue)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { if (it.length <= 4) code = it.uppercase() },
                    label = { Text("Short Code (e.g., MTB)") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onAdd(name, code) },
                enabled = name.isNotBlank()
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
