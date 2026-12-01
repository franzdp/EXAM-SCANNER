package com.example.ui.screens

import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.local.LearnerEntity
import com.example.data.model.GradeLevel
import com.example.domain.export.ExcelWorkbookCodec
import com.example.domain.export.ShareAndPrintHelper
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SchoolTopBar
import com.example.ui.theme.SchoolGreen
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LearnerManagementScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val learners by viewModel.learners.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedGradeFilter by remember { mutableStateOf<GradeLevel?>(null) }
    var selectedSectionFilter by remember { mutableStateOf("All") }

    var editingLearner by remember { mutableStateOf<LearnerEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var deletingLearner by remember { mutableStateOf<LearnerEntity?>(null) }
    var pendingImportList by remember { mutableStateOf<List<LearnerEntity>?>(null) }

    val importFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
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
                            ExcelWorkbookCodec.parseLearnersFromStream(stream, "$fileName $mime")
                        }.orEmpty()
                    }.getOrDefault(emptyList())
                }
                if (parsed.isEmpty()) {
                    Toast.makeText(
                        context,
                        "No valid learner rows found. Columns: Name, Grade, Section, Learner ID.",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    pendingImportList = parsed
                }
            }
        }
    }

    val sections = remember(learners, selectedGradeFilter) {
        val base = if (selectedGradeFilter == null) learners
        else learners.filter { it.gradeLevelCode == selectedGradeFilter!!.code }
        listOf("All") + base.map { it.section.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    }

    val filteredLearners = remember(learners, searchQuery, selectedGradeFilter, selectedSectionFilter) {
        learners.filter { l ->
            val matchGrade = selectedGradeFilter == null || l.gradeLevelCode == selectedGradeFilter!!.code
            val matchSec = selectedSectionFilter == "All" || l.section.equals(selectedSectionFilter, ignoreCase = true)
            val matchQuery = searchQuery.isBlank() ||
                l.fullName.contains(searchQuery, ignoreCase = true) ||
                l.learnerNumberId.contains(searchQuery, ignoreCase = true) ||
                l.section.contains(searchQuery, ignoreCase = true)
            matchGrade && matchSec && matchQuery
        }
    }

    Scaffold(
        topBar = {
            SchoolTopBar(
                title = "Learner Management",
                subtitle = "${learners.size} registered learners",
                onBack = onBack
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = SchoolGreen,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier.testTag("add_learner_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Learner")
            }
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
                    .widthIn(max = 820.dp)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Import & Template Actions
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            importFileLauncher.launch(
                                arrayOf(
                                    "text/csv",
                                    "text/comma-separated-values",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "application/vnd.ms-excel",
                                    "*/*"
                                )
                            )
                        },
                        modifier = Modifier.testTag("import_learners_button")
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Import CSV / Excel")
                    }
                    OutlinedButton(onClick = {
                        val template = ExcelWorkbookCodec.createSampleLearnersCsv(context)
                        ShareAndPrintHelper.shareFile(context, template, "text/csv", "Save Learner CSV Template")
                    }) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("CSV Template")
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    label = { Text("Search by name, section, or LRN/ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Grade Filter Chips
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = selectedGradeFilter == null,
                        onClick = { selectedGradeFilter = null; selectedSectionFilter = "All" },
                        label = { Text("All Grades") }
                    )
                    GradeLevel.entries.forEach { g ->
                        FilterChip(
                            selected = selectedGradeFilter == g,
                            onClick = { selectedGradeFilter = g; selectedSectionFilter = "All" },
                            label = { Text(g.displayName) }
                        )
                    }
                }

                if (sections.size > 1) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        sections.forEach { sec ->
                            FilterChip(
                                selected = selectedSectionFilter == sec,
                                onClick = { selectedSectionFilter = sec },
                                label = { Text(if (sec == "All") "All Sections" else "Sec. $sec") }
                            )
                        }
                    }
                }

                if (filteredLearners.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Default.Groups,
                        title = "No Learners Found",
                        message = "Add learners individually with the + button or import your class roster from a CSV or Excel (.xlsx) spreadsheet.",
                        actionLabel = "Add Learner",
                        onAction = { showAddDialog = true }
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredLearners, key = { it.id }) { learner ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = learner.fullName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        val gName = GradeLevel.fromCode(learner.gradeLevelCode).displayName
                                        val secPart = if (learner.section.isNotBlank()) " • Section ${learner.section}" else ""
                                        val idPart = if (learner.learnerNumberId.isNotBlank()) " • ID: ${learner.learnerNumberId}" else ""
                                        Text(
                                            text = "$gName$secPart$idPart",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { editingLearner = learner }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit learner")
                                    }
                                    IconButton(onClick = { deletingLearner = learner }) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Delete learner",
                                            tint = MaterialTheme.colorScheme.error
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

    if (showAddDialog || editingLearner != null) {
        LearnerEditorDialog(
            existing = editingLearner,
            onSave = { entity ->
                scope.launch {
                    viewModel.saveLearner(entity)
                    showAddDialog = false
                    editingLearner = null
                }
            },
            onDismiss = {
                showAddDialog = false
                editingLearner = null
            }
        )
    }

    deletingLearner?.let { target ->
        ConfirmActionDialog(
            title = "Delete Learner?",
            message = "Remove ${target.fullName} from the learner roster? Existing examination score records will remain intact.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                scope.launch {
                    viewModel.deleteLearner(target.id)
                    deletingLearner = null
                }
            },
            onDismiss = { deletingLearner = null }
        )
    }

    pendingImportList?.let { list ->
        AlertDialog(
            onDismissRequest = { pendingImportList = null },
            title = { Text("Import ${list.size} Learners?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Preview of first rows to import (duplicates will be skipped automatically):")
                    list.take(5).forEach { l ->
                        Text(
                            "• ${l.fullName} (${GradeLevel.fromCode(l.gradeLevelCode).displayName} ${l.section})",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (list.size > 5) Text("... and ${list.size - 5} more", style = MaterialTheme.typography.labelSmall)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            val inserted = viewModel.importLearners(list)
                            pendingImportList = null
                            Toast.makeText(context, "Imported $inserted new learner(s).", Toast.LENGTH_LONG).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen)
                ) { Text("Import Learners") }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingImportList = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LearnerEditorDialog(
    existing: LearnerEntity?,
    onSave: (LearnerEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var fullName by remember { mutableStateOf(existing?.fullName ?: "") }
    var gradeLevel by remember { mutableStateOf(GradeLevel.fromCode(existing?.gradeLevelCode ?: "5")) }
    var section by remember { mutableStateOf(existing?.section ?: "") }
    var learnerId by remember { mutableStateOf(existing?.learnerNumberId ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Learner" else "Edit Learner") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Complete Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Grade Level *", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GradeLevel.entries.forEach { g ->
                        FilterChip(
                            selected = gradeLevel == g,
                            onClick = { gradeLevel = g },
                            label = { Text(g.code) }
                        )
                    }
                }
                OutlinedTextField(
                    value = section,
                    onValueChange = { section = it },
                    label = { Text("Section *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = learnerId,
                    onValueChange = { learnerId = it },
                    label = { Text("Learner ID / LRN (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (fullName.isNotBlank()) {
                        onSave(
                            LearnerEntity(
                                id = existing?.id ?: 0L,
                                fullName = fullName.trim(),
                                gradeLevelCode = gradeLevel.code,
                                section = section.trim(),
                                learnerNumberId = learnerId.trim()
                            )
                        )
                    }
                },
                enabled = fullName.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
