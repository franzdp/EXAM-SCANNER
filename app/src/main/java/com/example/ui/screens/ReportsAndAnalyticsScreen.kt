package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ExamEntity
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
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.SchoolGreen
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReportsAndAnalyticsScreen(
    viewModel: MainViewModel,
    initialExamId: Long,
    onBack: () -> Unit,
    onOpenResult: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val exams by viewModel.exams.collectAsStateWithLifecycle()

    var selectedExam by remember { mutableStateOf<ExamEntity?>(null) }
    var examExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(exams, initialExamId) {
        if (selectedExam == null && exams.isNotEmpty()) {
            selectedExam = if (initialExamId > 0) {
                exams.firstOrNull { it.id == initialExamId } ?: exams.first()
            } else exams.first()
        }
    }

    val currentExam = selectedExam
    val results by (if (currentExam != null) {
        viewModel.observeResultsForExam(currentExam.id)
    } else {
        remember { kotlinx.coroutines.flow.flowOf(emptyList()) }
    }).collectAsStateWithLifecycle(initialValue = emptyList())

    val sheets by (if (currentExam != null) {
        viewModel.observeSheets(currentExam.id)
    } else {
        remember { kotlinx.coroutines.flow.flowOf(emptyList()) }
    }).collectAsStateWithLifecycle(initialValue = emptyList())

    val keyEntity by (if (currentExam != null) {
        viewModel.observeKey(currentExam.id)
    } else {
        remember { kotlinx.coroutines.flow.flowOf(null) }
    }).collectAsStateWithLifecycle(initialValue = null)

    var pendingSaveFile by remember { mutableStateOf<File?>(null) }
    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val src = pendingSaveFile
        if (uri != null && src != null) {
            val ok = ShareAndPrintHelper.copyFileToUri(context, src, uri)
            Toast.makeText(context, if (ok) "PDF saved" else "Save failed", Toast.LENGTH_SHORT).show()
        }
    }
    val saveExcelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        val src = pendingSaveFile
        if (uri != null && src != null) {
            val ok = ShareAndPrintHelper.copyFileToUri(context, src, uri)
            Toast.makeText(context, if (ok) "Excel report saved" else "Save failed", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        topBar = {
            SchoolTopBar(
                title = "Score Reports & Analytics",
                subtitle = "PDF, Excel, Print, Share & Item Analysis",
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
            if (exams.isEmpty() || currentExam == null) {
                Box(modifier = Modifier.padding(16.dp)) {
                    EmptyStateCard(
                        icon = Icons.Default.Analytics,
                        title = "No Examinations Available",
                        message = "Create an examination and scan learner answer sheets to generate class reports and item-level analytics."
                    )
                }
            } else {
                val keyMap = remember(keyEntity?.answersJson) {
                    keyEntity?.let { ScoringEngine.decodeKeyMap(it.answersJson) }.orEmpty()
                }
                val learnerSheetsCount = sheets.count { !it.isAnswerKeySheet }
                val analytics = remember(currentExam, keyMap, results, learnerSheetsCount, settings.passingThresholdPercent) {
                    ScoringEngine.computeClassAnalytics(
                        exam = currentExam,
                        answerKey = keyMap,
                        results = results,
                        totalAssignedSheets = learnerSheetsCount,
                        passingThresholdPercent = settings.passingThresholdPercent
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 840.dp)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        ExposedDropdownMenuBox(
                            expanded = examExpanded,
                            onExpandedChange = { examExpanded = !examExpanded }
                        ) {
                            OutlinedTextField(
                                value = "${currentExam.subjectName} • ${GradeLevel.fromCode(currentExam.gradeLevelCode).displayName} • ${currentExam.termLabel} ${currentExam.examTypeCode}",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Select Examination") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = examExpanded) },
                                modifier = Modifier
                                    .menuAnchor()
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = examExpanded,
                                onDismissRequest = { examExpanded = false }
                            ) {
                                exams.forEach { ex ->
                                    DropdownMenuItem(
                                        text = { Text("${ex.subjectName} • ${GradeLevel.fromCode(ex.gradeLevelCode).displayName} • ${ex.termLabel} ${ex.examTypeCode}") },
                                        onClick = {
                                            selectedExam = ex
                                            examExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Class Summary Analytics Cards
                    item {
                        SectionHeader(
                            title = "Class Performance Summary",
                            subtitle = "Passing threshold configured at ${settings.passingThresholdPercent.toInt()}%"
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AnalyticsBox("Class Average", ScoringEngine.formatPercent(analytics.classAveragePercent), NavyPrimary, Modifier.weight(1f))
                            AnalyticsBox("Highest / Lowest", "${analytics.highestScore} / ${analytics.lowestScore}", SchoolGreen, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AnalyticsBox("Passed (${settings.passingThresholdPercent.toInt()}%+)", "${analytics.passingCount}", SchoolGreen, Modifier.weight(1f))
                            AnalyticsBox("Needs Support", "${analytics.needsSupportCount}", AccentAmber, Modifier.weight(1f))
                            AnalyticsBox("Unscanned", "${analytics.unscannedCount}", MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
                        }
                    }

                    // Class Report Export Buttons
                    item {
                        SectionHeader(
                            title = "Export & Share Class Report",
                            subtitle = "Download, print, or share directly via Messenger and other apps"
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        val file = withContext(Dispatchers.IO) {
                                            PdfReportGenerator.generateClassReportPdf(context, currentExam, results, analytics)
                                        }
                                        ShareAndPrintHelper.shareFile(context, file, "application/pdf", "Share Class Report PDF")
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Share PDF")
                            }
                            OutlinedButton(onClick = {
                                scope.launch {
                                    val file = withContext(Dispatchers.IO) {
                                        PdfReportGenerator.generateClassReportPdf(context, currentExam, results, analytics)
                                    }
                                    pendingSaveFile = file
                                    savePdfLauncher.launch(file.name)
                                }
                            }) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Save PDF")
                            }
                            OutlinedButton(onClick = {
                                scope.launch {
                                    val file = withContext(Dispatchers.IO) {
                                        PdfReportGenerator.generateClassReportPdf(context, currentExam, results, analytics)
                                    }
                                    ShareAndPrintHelper.printPdfFile(context, file, "ClassReport_${currentExam.subjectCode}")
                                }
                            }) {
                                Icon(Icons.Default.Print, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Print PDF")
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        val file = withContext(Dispatchers.IO) {
                                            ExcelWorkbookCodec.exportClassReportXlsx(context, currentExam, results, analytics)
                                        }
                                        pendingSaveFile = file
                                        saveExcelLauncher.launch(file.name)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen)
                            ) {
                                Icon(Icons.Default.TableChart, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Save Excel (.xlsx)")
                            }
                            OutlinedButton(onClick = {
                                scope.launch {
                                    val file = withContext(Dispatchers.IO) {
                                        ExcelWorkbookCodec.exportClassReportXlsx(context, currentExam, results, analytics)
                                    }
                                    ShareAndPrintHelper.shareFile(
                                        context,
                                        file,
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "Share Excel Report"
                                    )
                                }
                            }) {
                                Icon(Icons.Default.Share, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Share Excel")
                            }
                        }
                    }

                    // Individual Learner Reports list
                    item {
                        SectionHeader(
                            title = "Individual Learner Results (${results.size})",
                            subtitle = "Tap a learner to view & export their individual score report"
                        )
                    }
                    if (results.isEmpty()) {
                        item {
                            Text(
                                "No scanned learner sheets yet for this examination.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(results.sortedByDescending { it.percentage }, key = { it.id }) { res ->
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
                                        Text(res.sheetCode, style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(
                                        "${res.correctCount}/${res.totalItems} (${ScoringEngine.formatPercent(res.percentage)})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (res.percentage >= settings.passingThresholdPercent) SchoolGreen else ErrorCrimson
                                    )
                                }
                            }
                        }
                    }

                    // Item-level Performance Analysis
                    item {
                        SectionHeader(
                            title = "Item Analysis (Difficulty Check)",
                            subtitle = "Shows % of learners who answered each item correctly"
                        )
                    }
                    items(analytics.itemStats, key = { it.itemNumber }) { stat ->
                        val barColor = when {
                            stat.correctRatePercent >= 75f -> SchoolGreen
                            stat.correctRatePercent >= 50f -> AccentAmber
                            else -> ErrorCrimson
                        }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Item #${stat.itemNumber} (Key: ${stat.correctAnswer.ifEmpty { "—" }})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "${stat.correctCount} correct • ${stat.incorrectCount} wrong (${ScoringEngine.formatPercent(stat.correctRatePercent)})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = barColor
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth((stat.correctRatePercent / 100f).coerceIn(0f, 1f))
                                            .fillMaxHeight()
                                            .background(barColor)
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

@Composable
private fun AnalyticsBox(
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
