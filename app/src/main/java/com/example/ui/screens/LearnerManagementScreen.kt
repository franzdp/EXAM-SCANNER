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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Class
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.ui.components.SectionHeader
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.SchoolGreen
import com.example.ui.viewmodel.ClassSubTab
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun LearnerManagementScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val activeSubTab by viewModel.classSubTab.collectAsStateWithLifecycle()
    val learners by viewModel.learners.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            SchoolTopBar(
                title = "Class",
                subtitle = "${learners.size} learners registered",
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
            LearnerManagementPane(
                viewModel = viewModel,
                activeSubTab = activeSubTab,
                onSelectSubTab = { viewModel.selectClassSubTab(it) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LearnerManagementPane(
    viewModel: MainViewModel,
    activeSubTab: ClassSubTab,
    onSelectSubTab: (ClassSubTab) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val learners by viewModel.learners.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val exams by viewModel.exams.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedGradeFilter by remember { mutableStateOf<GradeLevel?>(null) }
    var selectedSectionFilter by remember { mutableStateOf("All") }

    var editingLearner by remember { mutableStateOf<LearnerEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showAddSectionDialog by remember { mutableStateOf(false) }
    var deletingLearner by remember { mutableStateOf<LearnerEntity?>(null) }
    var pendingImport by remember { mutableStateOf<ExcelWorkbookCodec.BulkClassImportData?>(null) }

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
                val activeGradeCode = selectedGradeFilter?.code ?: settings.defaultGradeLevelCode
                val activeSection = if (selectedSectionFilter == "All") "" else selectedSectionFilter
                val parsed = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            ExcelWorkbookCodec.parseBulkClassesAndLearnersFromStream(
                                inputStream = stream,
                                fileNameOrMime = "$fileName $mime",
                                fallbackGradeCode = activeGradeCode,
                                fallbackSection = activeSection
                            )
                        }
                    }.getOrNull() ?: ExcelWorkbookCodec.BulkClassImportData(emptyList(), emptyList())
                }
                if (parsed.classes.isEmpty() && parsed.learners.isEmpty()) {
                    Toast.makeText(
                        context,
                        "No classes or learner names found. Upload the CSV template (Complete Name, Grade Level, Section, Learner ID).",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    pendingImport = parsed
                }
            }
        }
    }

    val allSectionsForGrade = remember(learners, settings.classSections, exams, selectedGradeFilter) {
        val gradeCode = selectedGradeFilter?.code
        val fromLearners = learners
            .filter { gradeCode == null || it.gradeLevelCode == gradeCode }
            .map { it.section.trim() }
        val fromSettings = settings.classSections
            .filter { gradeCode == null || it.gradeLevelCode == gradeCode }
            .map { it.sectionName.trim() }
        val fromExams = exams
            .filter { gradeCode == null || it.gradeLevelCode == gradeCode }
            .map { it.section.trim() }
        val distinct = (fromSettings + fromLearners + fromExams)
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.US) }
            .sorted()
        listOf("All") + distinct
    }

    val allKnownSectionsByGrade = remember(learners, settings.classSections, exams) {
        GradeLevel.entries.associate { grade ->
            val set = (
                settings.classSections.filter { it.gradeLevelCode == grade.code }.map { it.sectionName.trim() } +
                    learners.filter { it.gradeLevelCode == grade.code }.map { it.section.trim() } +
                    exams.filter { it.gradeLevelCode == grade.code }.map { it.section.trim() }
                )
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase(Locale.US) }
                .sorted()
            grade.code to set
        }
    }

    val uniqueNumberByLearnerId = remember(learners) {
        val map = HashMap<Long, String>(learners.size)
        learners
            .groupBy { it.gradeLevelCode to it.section.trim().lowercase(Locale.US) }
            .values
            .forEach { group ->
                group.sortedBy { it.id }.forEachIndexed { idx, learner ->
                    map[learner.id] = String.format(Locale.US, "%03d", idx + 1)
                }
            }
        map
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
        }.sortedWith(
            compareBy<LearnerEntity> { GradeLevel.fromCode(it.gradeLevelCode).sortOrder }
                .thenBy { it.section.lowercase(Locale.US) }
                .thenBy { it.id }
        )
    }

    val sectionCountTotal = allKnownSectionsByGrade.values.sumOf { it.size }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        if (activeSubTab == ClassSubTab.IMPORT_CLASSES) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 820.dp),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    SectionHeader(
                        title = "Bulk CSV & Class Sections",
                        subtitle = "Create Grade Levels & Sections or upload your class roster via CSV template"
                    )
                }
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
                            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("import_learners_button")
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Bulk Upload CSV Roster", fontWeight = FontWeight.Bold)
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val template = ExcelWorkbookCodec.createSampleLearnersCsv(context)
                                        ShareAndPrintHelper.shareFileViaMessenger(
                                            context = context,
                                            file = template,
                                            mimeType = "text/csv",
                                            chooserTitle = "Send CSV Template via Messenger"
                                        )
                                    },
                                    modifier = Modifier.testTag("download_csv_template_button")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("CSV Template (Messenger)")
                                }
                                OutlinedButton(
                                    onClick = { showAddSectionDialog = true },
                                    modifier = Modifier.testTag("add_section_button")
                                ) {
                                    Icon(Icons.Default.Class, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add Grade & Section")
                                }
                            }
                        }
                    }
                }
                item {
                    SectionHeader(
                        title = "Configured Grade & Sections ($sectionCountTotal)",
                        subtitle = "Tap any section to view and scroll its learners"
                    )
                }
                GradeLevel.entries.forEach { grade ->
                    val gradeSections = allKnownSectionsByGrade[grade.code].orEmpty()
                    val gradeCount = learners.count { it.gradeLevelCode == grade.code }
                    if (gradeSections.isNotEmpty() || gradeCount > 0) {
                        item(key = "sec_card_${grade.code}") {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${grade.displayName} • $gradeCount learner(s)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = NavyPrimary
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        gradeSections.forEach { sec ->
                                            val count = learners.count {
                                                it.gradeLevelCode == grade.code && it.section.equals(sec, ignoreCase = true)
                                            }
                                            FilterChip(
                                                selected = selectedGradeFilter == grade && selectedSectionFilter.equals(sec, ignoreCase = true),
                                                onClick = {
                                                    selectedGradeFilter = grade
                                                    selectedSectionFilter = sec
                                                    onSelectSubTab(ClassSubTab.LEARNERS)
                                                },
                                                label = { Text("Sec. $sec ($count)") }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 820.dp),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Class Roster (${filteredLearners.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = NavyPrimary
                            )
                            Text(
                                text = "$sectionCountTotal sections • Scroll to browse all learners",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { showAddSectionDialog = true },
                                modifier = Modifier.testTag("add_section_button")
                            ) {
                                Icon(Icons.Default.Class, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Section")
                            }
                            Button(
                                onClick = { showAddDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen),
                                modifier = Modifier.testTag("add_learner_fab")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Add Learner", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add")
                            }
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        label = { Text("Search name, section, or ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = selectedGradeFilter == null,
                                onClick = { selectedGradeFilter = null; selectedSectionFilter = "All" },
                                label = { Text("All Grades (${learners.size})") }
                            )
                        }
                        items(GradeLevel.entries) { g ->
                            val count = learners.count { it.gradeLevelCode == g.code }
                            FilterChip(
                                selected = selectedGradeFilter == g,
                                onClick = { selectedGradeFilter = g; selectedSectionFilter = "All" },
                                label = { Text(if (count > 0) "${g.displayName} ($count)" else g.displayName) }
                            )
                        }
                    }
                }

                if (allSectionsForGrade.size > 1) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(allSectionsForGrade) { sec ->
                                val secCount = if (sec == "All") {
                                    learners.count { selectedGradeFilter == null || it.gradeLevelCode == selectedGradeFilter!!.code }
                                } else {
                                    learners.count {
                                        (selectedGradeFilter == null || it.gradeLevelCode == selectedGradeFilter!!.code) &&
                                            it.section.equals(sec, ignoreCase = true)
                                    }
                                }
                                FilterChip(
                                    selected = selectedSectionFilter == sec,
                                    onClick = { selectedSectionFilter = sec },
                                    label = {
                                        Text(if (sec == "All") "All Sections ($secCount)" else "Sec. $sec ($secCount)")
                                    }
                                )
                            }
                        }
                    }
                }

                if (filteredLearners.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.Groups,
                            title = "No Learners Found",
                            message = "Tap Add above or switch to CSV & Sections on the left to import learners in bulk.",
                            actionLabel = "Add Learner",
                            onAction = { showAddDialog = true }
                        )
                    }
                } else {
                    items(filteredLearners, key = { it.id }) { learner ->
                        val seqBadge = uniqueNumberByLearnerId[learner.id] ?: "001"
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = NavyPrimary.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                        text = seqBadge,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = NavyPrimary,
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = learner.fullName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val gName = GradeLevel.fromCode(learner.gradeLevelCode).displayName
                                    val secPart = if (learner.section.isNotBlank()) " • Sec. ${learner.section}" else " • No Section"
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

    if (showAddDialog || editingLearner != null) {
        LearnerEditorDialog(
            existing = editingLearner,
            defaultGrade = selectedGradeFilter ?: GradeLevel.fromCode(settings.defaultGradeLevelCode),
            defaultSection = if (selectedSectionFilter != "All") selectedSectionFilter else "",
            knownSectionsByGrade = allKnownSectionsByGrade,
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

    if (showAddSectionDialog) {
        AddGradeSectionDialog(
            defaultGrade = selectedGradeFilter ?: GradeLevel.fromCode(settings.defaultGradeLevelCode),
            onAdd = { grade, secName, keepOpen ->
                scope.launch {
                    viewModel.addClassSection(grade.code, secName)
                    selectedGradeFilter = grade
                    selectedSectionFilter = secName.trim()
                    if (!keepOpen) showAddSectionDialog = false
                    Toast.makeText(
                        context,
                        "Added ${grade.displayName} - ${secName.trim()}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onDismiss = { showAddSectionDialog = false }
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

    pendingImport?.let { data ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = {
                Text(
                    when {
                        data.classes.isNotEmpty() && data.learners.isNotEmpty() ->
                            "Bulk Import ${data.classes.size} Class(es) & ${data.learners.size} Learner(s)?"
                        data.classes.isNotEmpty() ->
                            "Bulk Create ${data.classes.size} Class(es)?"
                        else ->
                            "Import ${data.learners.size} Learner(s)?"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (data.classes.isNotEmpty()) {
                        Text(
                            "Classes (${data.classes.size}):",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        val classPreview = data.classes.take(5).joinToString(", ") {
                            "${GradeLevel.fromCode(it.gradeLevelCode).displayName} - ${it.sectionName}"
                        }
                        val moreClasses = if (data.classes.size > 5) " +${data.classes.size - 5} more" else ""
                        Text(
                            "$classPreview$moreClasses",
                            style = MaterialTheme.typography.bodySmall,
                            color = NavyPrimary
                        )
                    }
                    if (data.learners.isNotEmpty()) {
                        Text(
                            "Learners (${data.learners.size}, duplicates skipped):",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        data.learners.take(5).forEach { l ->
                            val secPart = if (l.section.isNotBlank()) " - ${l.section}" else ""
                            Text(
                                "• ${l.fullName} (${GradeLevel.fromCode(l.gradeLevelCode).displayName}$secPart)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (data.learners.size > 5) {
                            Text("... and ${data.learners.size - 5} more", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            val (newClasses, newLearners) = viewModel.importClassesAndLearners(
                                data.classes,
                                data.learners
                            )
                            pendingImport = null
                            Toast.makeText(
                                context,
                                "Created $newClasses new class(es) and imported $newLearners learner(s).",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen)
                ) { Text("Import Now") }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingImport = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddGradeSectionDialog(
    defaultGrade: GradeLevel,
    onAdd: (grade: GradeLevel, sectionName: String, keepOpen: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var grade by remember { mutableStateOf(defaultGrade) }
    var sectionName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Grade & Section") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "You can create multiple Grade Levels and Sections.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Select Grade Level *", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GradeLevel.entries.forEach { g ->
                        FilterChip(
                            selected = grade == g,
                            onClick = { grade = g },
                            label = { Text(g.displayName) }
                        )
                    }
                }
                OutlinedTextField(
                    value = sectionName,
                    onValueChange = { sectionName = it },
                    label = { Text("Section Name * (e.g., Rizal)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_new_section_name")
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        if (sectionName.isNotBlank()) {
                            val sec = sectionName.trim()
                            sectionName = ""
                            onAdd(grade, sec, true)
                        }
                    },
                    enabled = sectionName.isNotBlank()
                ) { Text("Save & Add Another") }
                Button(
                    onClick = { if (sectionName.isNotBlank()) onAdd(grade, sectionName, false) },
                    enabled = sectionName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                ) { Text("Save") }
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LearnerEditorDialog(
    existing: LearnerEntity?,
    defaultGrade: GradeLevel,
    defaultSection: String,
    knownSectionsByGrade: Map<String, List<String>>,
    onSave: (LearnerEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var fullName by remember { mutableStateOf(existing?.fullName ?: "") }
    var gradeLevel by remember {
        mutableStateOf(
            if (existing != null) GradeLevel.fromCode(existing.gradeLevelCode) else defaultGrade
        )
    }
    var section by remember { mutableStateOf(existing?.section ?: defaultSection) }
    var learnerId by remember { mutableStateOf(existing?.learnerNumberId ?: "") }

    val sectionsForGrade = knownSectionsByGrade[gradeLevel.code].orEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Learner" else "Edit Learner") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
                if (sectionsForGrade.isNotEmpty()) {
                    Text("Existing Sections in ${gradeLevel.displayName}", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        sectionsForGrade.forEach { sec ->
                            FilterChip(
                                selected = section.equals(sec, ignoreCase = true),
                                onClick = { section = sec },
                                label = { Text(sec) }
                            )
                        }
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
