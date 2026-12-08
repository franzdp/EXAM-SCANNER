package com.example.ui.screens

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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ExamType
import com.example.data.model.GradeLevel
import com.example.data.model.ItemCheckStatus
import com.example.domain.export.PdfReportGenerator
import com.example.domain.export.ShareAndPrintHelper
import com.example.domain.scoring.ScoringEngine
import com.example.ui.components.SchoolTopBar
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.SchoolGreen
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScoreResultScreen(
    viewModel: MainViewModel,
    resultId: Long,
    onBack: () -> Unit,
    onScanAnother: (Long) -> Unit,
    onRescanSheet: (Long, String) -> Unit = { examId, _ -> onScanAnother(examId) }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val result by viewModel.observeScanResult(resultId).collectAsStateWithLifecycle(initialValue = null)
    val exam by (if (result != null) viewModel.observeExam(result!!.examId) else remember { kotlinx.coroutines.flow.flowOf(null) })
        .collectAsStateWithLifecycle(initialValue = null)
    val keyEntity by (if (result != null) viewModel.observeKey(result!!.examId) else remember { kotlinx.coroutines.flow.flowOf(null) })
        .collectAsStateWithLifecycle(initialValue = null)

    var pendingPdfFile by remember { mutableStateOf<File?>(null) }
    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val src = pendingPdfFile
        if (uri != null && src != null) {
            val ok = ShareAndPrintHelper.copyFileToUri(context, src, uri)
            Toast.makeText(context, if (ok) "Report PDF saved" else "Save failed", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        topBar = {
            SchoolTopBar(
                title = "Learner Score Result",
                subtitle = result?.sheetCode,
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
            val res = result
            val ex = exam
            if (res == null || ex == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Loading examination score...")
                }
            } else {
                val keyMap = remember(keyEntity?.answersJson) {
                    keyEntity?.let { ScoringEngine.decodeKeyMap(it.answersJson) }.orEmpty()
                }
                val detected = remember(res.detectedAnswersJson) {
                    ScoringEngine.decodeDetectedAnswers(res.detectedAnswersJson)
                }
                val (_, comparisons) = remember(detected, keyMap, ex.totalItems) {
                    ScoringEngine.evaluateSheet(detected, keyMap, ex.totalItems)
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Score Hero Card
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = NavyPrimary)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = res.learnerName,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${ex.subjectName} • ${GradeLevel.fromCode(ex.gradeLevelCode).displayName} • ${ex.termLabel} ${ExamType.fromCode(ex.examTypeCode).displayName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                                Text(
                                    text = "Sheet Code: ${res.sheetCode}",
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF9DE6C0)
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    Column {
                                        Text("FINAL SCORE", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f))
                                        Text(
                                            text = "${res.correctCount} / ${res.totalItems}",
                                            style = MaterialTheme.typography.displaySmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("PERCENTAGE", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f))
                                        Text(
                                            text = ScoringEngine.formatPercent(res.percentage),
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = Color(0xFF9DE6C0),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Breakdown chips
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MiniBreakdownBox("Correct", "${res.correctCount}", SchoolGreen, Modifier.weight(1f))
                            MiniBreakdownBox("Incorrect", "${res.incorrectCount}", ErrorCrimson, Modifier.weight(1f))
                            MiniBreakdownBox("Unanswered", "${res.unansweredCount}", MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
                        }
                    }

                    // Report Export & Share Actions
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(onClick = {
                                scope.launch {
                                    val file = withContext(Dispatchers.IO) {
                                        PdfReportGenerator.generateIndividualReportPdf(context, ex, res, comparisons)
                                    }
                                    pendingPdfFile = file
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
                                        PdfReportGenerator.generateIndividualReportPdf(context, ex, res, comparisons)
                                    }
                                    ShareAndPrintHelper.printPdfFile(context, file, "Report_${res.sheetCode}")
                                }
                            }) {
                                Icon(Icons.Default.Print, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Print")
                            }
                            Button(onClick = {
                                scope.launch {
                                    val file = withContext(Dispatchers.IO) {
                                        PdfReportGenerator.generateIndividualReportPdf(context, ex, res, comparisons)
                                    }
                                    ShareAndPrintHelper.shareFile(context, file, "application/pdf", "Share Learner Score Report")
                                }
                            }) {
                                Icon(Icons.Default.Share, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Share Report")
                            }
                            Button(
                                onClick = { onScanAnother(ex.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen)
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Scan Next")
                            }
                            OutlinedButton(
                                onClick = { onRescanSheet(ex.id, res.sheetCode) }
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Rescan Sheet")
                            }
                        }
                    }

                    item {
                        SectionHeader(
                            title = "Item-by-Item Comparison",
                            subtitle = "Learner answer compared with Answer Key v${res.keyVersionUsed}"
                        )
                    }

                    items(comparisons, key = { it.itemNumber }) { cmp ->
                        val (statusColor, statusIcon, statusText) = when (cmp.status) {
                            ItemCheckStatus.CORRECT -> Triple(SchoolGreen, Icons.Default.CheckCircle, "Correct")
                            ItemCheckStatus.INCORRECT -> Triple(ErrorCrimson, Icons.Default.Cancel, "Incorrect")
                            ItemCheckStatus.UNANSWERED -> Triple(MaterialTheme.colorScheme.onSurfaceVariant, Icons.Default.Help, "Blank")
                            ItemCheckStatus.NEEDS_REVIEW -> Triple(AccentAmber, Icons.Default.Help, "Review")
                        }
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "#${cmp.itemNumber}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(48.dp)
                                )
                                Text(
                                    text = "Learner: ${cmp.learnerAnswer ?: "—"}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "Key: ${cmp.correctAnswer ?: "—"}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(statusIcon, contentDescription = statusText, tint = statusColor)
                                    Spacer(Modifier.width(4.dp))
                                    Text(statusText, style = MaterialTheme.typography.labelMedium, color = statusColor)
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
private fun MiniBreakdownBox(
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
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
