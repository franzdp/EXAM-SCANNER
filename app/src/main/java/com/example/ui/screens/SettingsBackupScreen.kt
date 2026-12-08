package com.example.ui.screens

import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TableChart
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.GradeLevel
import com.example.data.model.ScanSensitivity
import com.example.data.model.SheetLayoutType
import com.example.data.model.SubjectConfig
import com.example.data.repository.FullBackupPayload
import com.example.domain.export.ExcelWorkbookCodec
import com.example.domain.export.ShareAndPrintHelper
import com.example.domain.scoring.SheetCodeGenerator
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.SchoolTopBar
import com.example.ui.components.SectionHeader
import com.example.ui.theme.SchoolGreen
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.SettingsSubTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsBackupScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val activeSubTab by viewModel.settingsSubTab.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            SchoolTopBar(
                title = "Settings and Backup",
                subtitle = "Offline school config, sensitivity & data safety",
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
            SettingsBackupPane(
                viewModel = viewModel,
                activeSubTab = activeSubTab
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsBackupPane(
    viewModel: MainViewModel,
    activeSubTab: SettingsSubTab
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val exams by viewModel.exams.collectAsStateWithLifecycle()
    val learners by viewModel.learners.collectAsStateWithLifecycle()
    val answerKeys by viewModel.answerKeys.collectAsStateWithLifecycle()
    val allSheets by viewModel.allSheets.collectAsStateWithLifecycle()
    val results by viewModel.scanResults.collectAsStateWithLifecycle()

    var schoolName by remember { mutableStateOf(settings.schoolName) }
    var defaultTeacherName by remember { mutableStateOf(settings.defaultTeacherName) }
    var district by remember { mutableStateOf(settings.schoolDistrict) }
    var schoolHead by remember { mutableStateOf(settings.schoolHead) }
    var logoPath by remember { mutableStateOf(settings.schoolLogoPath) }
    var defaultGrade by remember { mutableStateOf(GradeLevel.fromCode(settings.defaultGradeLevelCode)) }
    var defaultChoices by remember { mutableIntStateOf(settings.defaultMcqChoicesCount) }
    var defaultLayout by remember { mutableStateOf(settings.defaultLayoutType) }
    var sensitivity by remember { mutableStateOf(settings.scanSensitivity) }
    var thresholdText by remember { mutableStateOf(settings.passingThresholdPercent.toInt().toString()) }
    var subjects by remember { mutableStateOf(settings.customSubjects) }

    LaunchedEffect(settings) {
        schoolName = settings.schoolName
        defaultTeacherName = settings.defaultTeacherName
        district = settings.schoolDistrict
        schoolHead = settings.schoolHead
        logoPath = settings.schoolLogoPath
        defaultGrade = GradeLevel.fromCode(settings.defaultGradeLevelCode)
        defaultChoices = settings.defaultMcqChoicesCount
        defaultLayout = settings.defaultLayoutType
        sensitivity = settings.scanSensitivity
        thresholdText = settings.passingThresholdPercent.toInt().toString()
        subjects = settings.customSubjects
    }

    var showAddSubjectDialog by remember { mutableStateOf(false) }
    var showClearConfirm1 by remember { mutableStateOf(false) }
    var showClearConfirm2 by remember { mutableStateOf(false) }
    var pendingRestoreJson by remember { mutableStateOf<String?>(null) }
    var pendingExcelFile by remember { mutableStateOf<File?>(null) }

    // School Logo via Zero-Permission Photo Picker
    val logoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val savedPath = withContext(Dispatchers.IO) {
                    val dir = File(context.filesDir, "logos").apply { mkdirs() }
                    val outFile = File(dir, "school_logo.jpg")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(outFile).use { output -> input.copyTo(output) }
                    }
                    outFile.absolutePath
                }
                logoPath = savedPath
                viewModel.updateSettings(settings.copy(schoolLogoPath = savedPath))
                Toast.makeText(context, "School logo updated", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val logoBase64 = withContext(Dispatchers.IO) {
                    val path = settings.schoolLogoPath
                    val f = if (path.isNotBlank()) File(path) else null
                    if (f != null && f.exists()) {
                        runCatching {
                            Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
                        }.getOrDefault("")
                    } else {
                        ""
                    }
                }
                val json = viewModel.exportBackupJson(schoolLogoBase64 = logoBase64)
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        }
                        true
                    }.getOrDefault(false)
                }
                Toast.makeText(
                    context,
                    if (ok) "Complete backup exported (all teachers, learners, keys & scores)" else "Export failed",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    val backupRestoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
                    }.getOrNull()
                }
                if (raw.isNullOrBlank()) {
                    Toast.makeText(context, "Unable to read backup file", Toast.LENGTH_SHORT).show()
                } else {
                    pendingRestoreJson = raw
                }
            }
        }
    }

    val exportAllExcelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        val src = pendingExcelFile
        if (uri != null && src != null) {
            val ok = ShareAndPrintHelper.copyFileToUri(context, src, uri)
            Toast.makeText(context, if (ok) "All records Excel exported" else "Export failed", Toast.LENGTH_SHORT).show()
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (activeSubTab == SettingsSubTab.SCHOOL) {
                SectionHeader(title = "School Profile & Logo")

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(64.dp),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        if (logoPath.isNotBlank() && File(logoPath).exists()) {
                            AsyncImage(
                                model = Uri.fromFile(File(logoPath)),
                                contentDescription = "School logo",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.img_bagacay_crest),
                                contentDescription = "Default school crest",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) {
                            Icon(Icons.Default.Image, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Choose Logo")
                        }
                        if (logoPath.isNotBlank()) {
                            OutlinedButton(onClick = {
                                logoPath = ""
                                scope.launch { viewModel.updateSettings(settings.copy(schoolLogoPath = "")) }
                            }) { Text("Reset") }
                        }
                    }
                }

                OutlinedTextField(
                    value = schoolName,
                    onValueChange = { schoolName = it },
                    label = { Text("School Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = defaultTeacherName,
                    onValueChange = { defaultTeacherName = it },
                    label = { Text("Default Teacher Name (Printed on Answer Sheets)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = district,
                    onValueChange = { district = it },
                    label = { Text("Division / District") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = schoolHead,
                    onValueChange = { schoolHead = it },
                    label = { Text("School Head / Principal (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } // end SCHOOL

            if (activeSubTab == SettingsSubTab.OMR) {
                SectionHeader(title = "Examination & OMR Defaults")

                Text("Default Grade Level", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GradeLevel.entries.forEach { g ->
                        FilterChip(
                            selected = defaultGrade == g,
                            onClick = { defaultGrade = g },
                            label = { Text(g.displayName) }
                        )
                    }
                }

                Text("Default MCQ Choices", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(3 to "A–C", 4 to "A–D", 5 to "A–E").forEach { (c, lbl) ->
                        FilterChip(
                            selected = defaultChoices == c,
                            onClick = { defaultChoices = c },
                            label = { Text(lbl) }
                        )
                    }
                }

                Text("Default Answer Sheet Layout", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SheetLayoutType.entries.forEach { lt ->
                        FilterChip(
                            selected = defaultLayout == lt,
                            onClick = { defaultLayout = lt },
                            label = { Text(lt.displayName) }
                        )
                    }
                }

                Text("OMR Scanning Sensitivity", style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ScanSensitivity.entries.forEach { sens ->
                        Card(
                            onClick = { sensitivity = sens },
                            colors = CardDefaults.cardColors(
                                containerColor = if (sensitivity == sens) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(sens.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(sens.description, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = thresholdText,
                    onValueChange = { if (it.all { c -> c.isDigit() } && it.length <= 3) thresholdText = it },
                    label = { Text("Passing Score Threshold (%)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } // end OMR

            if (activeSubTab == SettingsSubTab.SUBJECTS) {
                SectionHeader(title = "Customizable Subjects")
                // Customizable Subjects
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("School Subjects", style = MaterialTheme.typography.titleSmall)
                    OutlinedButton(onClick = { showAddSubjectDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Add Subject")
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    subjects.forEach { subj ->
                        FilterChip(
                            selected = true,
                            onClick = {},
                            label = { Text("${subj.name} (${subj.code})") }
                        )
                    }
                }
            } // end SUBJECTS

            if (activeSubTab != SettingsSubTab.BACKUP) {

                Button(
                    onClick = {
                        scope.launch {
                            viewModel.updateSettings(
                                settings.copy(
                                    schoolName = schoolName.trim().ifEmpty { "BAGACAY ELEMENTARY SCHOOL" },
                                    defaultTeacherName = defaultTeacherName.trim(),
                                    schoolDistrict = district.trim(),
                                    schoolHead = schoolHead.trim(),
                                    schoolLogoPath = logoPath,
                                    defaultGradeLevelCode = defaultGrade.code,
                                    defaultMcqChoicesCount = defaultChoices,
                                    defaultLayoutType = defaultLayout,
                                    scanSensitivity = sensitivity,
                                    passingThresholdPercent = (thresholdText.toFloatOrNull() ?: 75f).coerceIn(10f, 100f),
                                    customSubjects = subjects
                                )
                            )
                            Toast.makeText(context, "Settings saved", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save Settings")
                }
            } // end Save Settings block

            if (activeSubTab == SettingsSubTab.BACKUP) {
                SectionHeader(
                    title = "Complete Backup, Restore & Export",
                    subtitle = "Exports all teachers, learners, scores, exams, answer keys, grade levels, sections, subjects, and school settings"
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(onClick = {
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        backupExportLauncher.launch("BagacayCompleteBackup_$stamp.json")
                    }) {
                        Icon(Icons.Default.Backup, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Export Complete JSON Backup")
                    }
                    OutlinedButton(onClick = {
                        backupRestoreLauncher.launch(arrayOf("application/json", "*/*"))
                    }) {
                        Icon(Icons.Default.Restore, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Restore Complete Backup")
                    }
                    OutlinedButton(onClick = {
                        scope.launch {
                            val file = withContext(Dispatchers.IO) {
                                ExcelWorkbookCodec.exportAllRecordsXlsx(
                                    context = context,
                                    exams = exams,
                                    allResults = results,
                                    settings = settings,
                                    learners = learners,
                                    answerKeys = answerKeys,
                                    allSheets = allSheets
                                )
                            }
                            pendingExcelFile = file
                            exportAllExcelLauncher.launch(file.name)
                        }
                    }) {
                        Icon(Icons.Default.TableChart, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Export All Data (.xlsx)")
                    }
                }

                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { showClearConfirm1 = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Clear All Examinations & Learners")
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_bagacay_crest),
                            contentDescription = "Bagacay Elementary School Official Seal",
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape),
                            contentScale = ContentScale.Fit
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(id = R.string.innovation_credit),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Bagacay Elementary School • District of Culasi",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } // end BACKUP

                Spacer(Modifier.height(16.dp))
            }
        }

    if (showAddSubjectDialog) {
        var sName by remember { mutableStateOf("") }
        var sCode by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddSubjectDialog = false },
            title = { Text("Add Subject") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = sName, onValueChange = { sName = it }, label = { Text("Subject Name") }, singleLine = true)
                    OutlinedTextField(value = sCode, onValueChange = { if (it.length <= 4) sCode = it.uppercase() }, label = { Text("Code (3–4 letters)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val code = sCode.ifBlank { SheetCodeGenerator.resolveSubjectCode(sName, subjects) }
                        val updated = (subjects + SubjectConfig(sName.trim(), code.uppercase())).distinctBy { it.name.lowercase() }
                        subjects = updated
                        scope.launch { viewModel.updateSettings(settings.copy(customSubjects = updated)) }
                        showAddSubjectDialog = false
                    },
                    enabled = sName.isNotBlank()
                ) { Text("Add") }
            },
            dismissButton = { OutlinedButton(onClick = { showAddSubjectDialog = false }) { Text("Cancel") } }
        )
    }

    pendingRestoreJson?.let { raw ->
        ConfirmActionDialog(
            title = "Restore Backup File?",
            message = "Restoring this backup will replace current examinations, learners, answer keys, and scores on this device with the backup data.",
            confirmLabel = "Restore Now",
            isDestructive = true,
            onConfirm = {
                pendingRestoreJson = null
                scope.launch {
                    val restoredLogoPath = withContext(Dispatchers.IO) {
                        runCatching {
                            val parsed = Json { ignoreUnknownKeys = true }.decodeFromString<FullBackupPayload>(raw)
                            if (parsed.schoolLogoBase64.isNotBlank()) {
                                val bytes = Base64.decode(parsed.schoolLogoBase64, Base64.DEFAULT)
                                val dir = File(context.filesDir, "logos").apply { mkdirs() }
                                val outFile = File(dir, "school_logo.jpg")
                                outFile.writeBytes(bytes)
                                outFile.absolutePath
                            } else {
                                null
                            }
                        }.getOrNull()
                    }
                    val res = viewModel.restoreBackupJson(rawJson = raw, restoredLogoPath = restoredLogoPath)
                    Toast.makeText(
                        context,
                        res.fold(
                            onSuccess = {
                                "Restored ${it.exams.size} exams, ${it.learners.size} learners, ${it.scanResults.size} scores, and ${it.answerKeys.size} keys!"
                            },
                            onFailure = { "Invalid backup file: ${it.message}" }
                        ),
                        Toast.LENGTH_LONG
                    ).show()
                }
            },
            onDismiss = { pendingRestoreJson = null }
        )
    }

    if (showClearConfirm1) {
        ConfirmActionDialog(
            title = "Clear All Data?",
            message = "This will permanently delete all examinations, answer keys, learners, and score reports. Have you exported a JSON backup first?",
            confirmLabel = "Continue",
            isDestructive = true,
            onConfirm = {
                showClearConfirm1 = false
                showClearConfirm2 = true
            },
            onDismiss = { showClearConfirm1 = false }
        )
    }

    if (showClearConfirm2) {
        ConfirmActionDialog(
            title = "Final Confirmation",
            message = "Confirm permanent deletion of all local examination and learner records?",
            confirmLabel = "Delete Everything",
            isDestructive = true,
            onConfirm = {
                showClearConfirm2 = false
                scope.launch {
                    viewModel.clearAllData()
                    Toast.makeText(context, "All records cleared", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showClearConfirm2 = false }
        )
    }
}
