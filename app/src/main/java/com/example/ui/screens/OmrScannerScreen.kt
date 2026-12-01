package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AnswerSheetEntity
import com.example.data.local.ExamEntity
import com.example.data.local.ScanResultEntity
import com.example.data.model.DetectedItemAnswer
import com.example.data.model.GradeLevel
import com.example.data.model.QuestionType
import com.example.data.model.ReviewReason
import com.example.data.model.ScanMode
import com.example.domain.omr.AlignmentStatus
import com.example.domain.omr.LiveFramePreviewStatus
import com.example.domain.omr.OmrScanOutput
import com.example.domain.omr.OmrScannerEngine
import com.example.domain.omr.OmrSheetLayout
import com.example.domain.scoring.ScoringEngine
import com.example.domain.scoring.SheetCodeGenerator
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SchoolTopBar
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.SchoolGreen
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

private data class PendingVerificationSession(
    val exam: ExamEntity,
    val sheetCode: String,
    val matchedSheet: AnswerSheetEntity?,
    val isAnswerKeySheet: Boolean,
    val hasAnswerKey: Boolean,
    val mismatchWarning: SheetCodeGenerator.ExamMismatchWarning?,
    val omrOutput: OmrScanOutput,
    val existingDuplicate: ScanResultEntity?
)

private data class BatchScannedItem(
    val sheetCode: String,
    val learnerName: String,
    val scoreText: String
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OmrScannerScreen(
    viewModel: MainViewModel,
    initialExamId: Long,
    initialModeName: String,
    onBack: () -> Unit,
    onGoAnswerKey: (Long) -> Unit,
    onIndividualResultSaved: (Long) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val exams by viewModel.exams.collectAsStateWithLifecycle()

    var scanMode by remember {
        mutableStateOf(
            runCatching { ScanMode.valueOf(initialModeName) }.getOrDefault(ScanMode.INDIVIDUAL)
        )
    }
    var selectedExam by remember { mutableStateOf<ExamEntity?>(null) }
    var examMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(exams, initialExamId) {
        if (selectedExam == null && exams.isNotEmpty()) {
            selectedExam = if (initialExamId > 0) {
                exams.firstOrNull { it.id == initialExamId } ?: exams.first()
            } else exams.first()
        }
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    var torchEnabled by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    var liveStatus by remember {
        mutableStateOf(
            LiveFramePreviewStatus(
                qrPayload = null,
                cornersFoundCount = 0,
                alignmentStatus = AlignmentStatus.NOT_FOUND,
                guidanceMessage = "Place printed sheet flat under bright even lighting"
            )
        )
    }
    var isProcessingCapture by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var showInstructionsDialog by remember { mutableStateOf(false) }

    var pendingSession by remember { mutableStateOf<PendingVerificationSession?>(null) }
    val editableItems = remember { mutableStateListOf<DetectedItemAnswer>() }
    var duplicateRescanConfirmed by remember { mutableStateOf(false) }
    var mismatchProceedConfirmed by remember { mutableStateOf(false) }
    var showMismatchDialog by remember { mutableStateOf(false) }
    var anyManualCorrectionMade by remember { mutableStateOf(false) }

    val batchHistory = remember { mutableStateListOf<BatchScannedItem>() }

    suspend fun handleScannedBitmap(bitmap: Bitmap) {
        isProcessingCapture = true
        scanError = null
        val examLookupMap = exams.associateBy { it.id }
        val output = withContext(Dispatchers.Default) {
            OmrScannerEngine.processSheetBitmap(
                sourceBitmap = bitmap,
                knownExam = selectedExam,
                examLookup = { id -> examLookupMap[id] },
                sensitivity = settings.scanSensitivity
            )
        }
        if (!output.success) {
            scanError = output.errorMessage ?: "Unable to read answer sheet."
            isProcessingCapture = false
            return
        }

        val qrMatchedExam = output.qrPayload?.let { examLookupMap[it.examId] }
        val mismatchWarning = SheetCodeGenerator.detectExamMismatch(
            expectedExam = selectedExam,
            qrPayload = output.qrPayload,
            detectedExam = qrMatchedExam
        )

        val resolvedExam = qrMatchedExam ?: selectedExam
        if (resolvedExam == null) {
            scanError = "Could not determine which examination this sheet belongs to."
            isProcessingCapture = false
            return
        }

        val sheetCode = output.qrPayload?.sheetCode
            ?: if (scanMode == ScanMode.ANSWER_KEY) SheetCodeGenerator.ANSWER_KEY_CODE else "MANUAL_SCAN"
        val isKeySheet = scanMode == ScanMode.ANSWER_KEY ||
            sheetCode.equals(SheetCodeGenerator.ANSWER_KEY_CODE, ignoreCase = true)

        val keyForResolvedExam = if (!isKeySheet) {
            viewModel.repository.getKeyForExam(resolvedExam.id)
        } else null
        val hasAnswerKey = isKeySheet || keyForResolvedExam != null

        // Only block immediately when the right paper is scanned without a key;
        // if a WRONG test paper was scanned, always show the wrong-paper warning first!
        if (!isKeySheet && !hasAnswerKey && mismatchWarning == null) {
            scanError = "Answer key for ${resolvedExam.subjectName} is not set yet. Complete the answer key before scanning learner sheets."
            isProcessingCapture = false
            return
        }

        val matchedSheet = viewModel.repository.getSheetByCode(resolvedExam.id, sheetCode)
        val existingDuplicate = if (!isKeySheet) {
            viewModel.repository.getExistingScanResult(resolvedExam.id, sheetCode)
        } else null

        editableItems.clear()
        editableItems.addAll(output.detectedAnswers)
        duplicateRescanConfirmed = false
        mismatchProceedConfirmed = false
        showMismatchDialog = mismatchWarning != null
        anyManualCorrectionMade = false

        pendingSession = PendingVerificationSession(
            exam = resolvedExam,
            sheetCode = sheetCode,
            matchedSheet = matchedSheet,
            isAnswerKeySheet = isKeySheet,
            hasAnswerKey = hasAnswerKey,
            mismatchWarning = mismatchWarning,
            omrOutput = output,
            existingDuplicate = existingDuplicate
        )
        isProcessingCapture = false
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                }
                if (bmp != null) {
                    handleScannedBitmap(bmp)
                } else {
                    scanError = "Failed to load selected sheet image."
                }
            }
        }
    }

    Scaffold(
        topBar = {
            SchoolTopBar(
                title = "OMR Answer Sheet Scanner",
                subtitle = scanMode.displayName,
                onBack = {
                    if (pendingSession != null) pendingSession = null else onBack()
                },
                actions = {
                    IconButton(onClick = { showInstructionsDialog = true }) {
                        Icon(Icons.Default.HelpOutline, contentDescription = "Scanning Instructions")
                    }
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
            if (exams.isEmpty()) {
                Box(modifier = Modifier.padding(16.dp)) {
                    EmptyStateCard(
                        icon = Icons.Default.CameraAlt,
                        title = "No Examination Found",
                        message = "Create an examination and set up its answer key before scanning printed answer sheets."
                    )
                }
            } else if (pendingSession != null) {
                val session = pendingSession!!
                VerificationReviewPanel(
                    session = session,
                    editableItems = editableItems,
                    duplicateConfirmed = duplicateRescanConfirmed,
                    mismatchProceedConfirmed = mismatchProceedConfirmed,
                    onConfirmDuplicateOverwrite = { duplicateRescanConfirmed = true },
                    onConfirmMismatchProceed = {
                        mismatchProceedConfirmed = true
                        showMismatchDialog = false
                        session.mismatchWarning?.detectedExam?.let { detected ->
                            selectedExam = detected
                        }
                    },
                    onGoAnswerKey = { examId ->
                        pendingSession = null
                        showMismatchDialog = false
                        onGoAnswerKey(examId)
                    },
                    onUpdateItemAnswer = { idx, newChoice ->
                        val cur = editableItems[idx]
                        editableItems[idx] = cur.copy(
                            selectedAnswer = newChoice,
                            manuallyVerified = true
                        )
                        anyManualCorrectionMade = true
                    },
                    onRetake = {
                        pendingSession = null
                        showMismatchDialog = false
                    },
                    onConfirmAndSave = {
                        scope.launch {
                            val listCopy = editableItems.toList()
                            if (session.isAnswerKeySheet) {
                                val keyMap = listCopy.mapNotNull { item ->
                                    item.selectedAnswer?.let { item.itemNumber to it }
                                }.toMap()
                                val ver = viewModel.saveAnswerKey(
                                    exam = session.exam,
                                    answers = keyMap,
                                    source = "Scanned AS_KEY",
                                    revisionNote = "Extracted via OMR camera scan"
                                )
                                Toast.makeText(context, "Saved Answer Key v$ver!", Toast.LENGTH_LONG).show()
                                pendingSession = null
                                onGoAnswerKey(session.exam.id)
                            } else {
                                val savedId = viewModel.saveScanResult(
                                    exam = session.exam,
                                    sheet = session.matchedSheet,
                                    sheetCode = session.sheetCode,
                                    detectedAnswers = listCopy,
                                    wasManuallyCorrected = anyManualCorrectionMade,
                                    isRescanOverwrite = session.existingDuplicate != null
                                )
                                if (scanMode == ScanMode.BATCH) {
                                    val savedRec = viewModel.repository.getExistingScanResult(session.exam.id, session.sheetCode)
                                    val scoreTxt = if (savedRec != null) {
                                        "${savedRec.correctCount}/${savedRec.totalItems} (${ScoringEngine.formatPercent(savedRec.percentage)})"
                                    } else "Saved"
                                    batchHistory.add(
                                        0,
                                        BatchScannedItem(
                                            sheetCode = session.sheetCode,
                                            learnerName = session.matchedSheet?.learnerNameSnapshot ?: session.sheetCode,
                                            scoreText = scoreTxt
                                        )
                                    )
                                    Toast.makeText(context, "Saved ${session.sheetCode}: $scoreTxt", Toast.LENGTH_SHORT).show()
                                    pendingSession = null
                                } else {
                                    pendingSession = null
                                    onIndividualResultSaved(savedId)
                                }
                            }
                        }
                    }
                )
            } else {
                // Live CameraX + Controls
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 820.dp)
                ) {
                    // Mode & Exam selector strip
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ScanMode.entries.forEach { m ->
                                FilterChip(
                                    selected = scanMode == m,
                                    onClick = { scanMode = m; scanError = null },
                                    label = { Text(m.displayName) }
                                )
                            }
                        }
                        ExposedDropdownMenuBox(
                            expanded = examMenuExpanded,
                            onExpandedChange = { examMenuExpanded = !examMenuExpanded }
                        ) {
                            val label = selectedExam?.let {
                                "${it.subjectName} • ${GradeLevel.fromCode(it.gradeLevelCode).displayName} • ${it.termLabel} ${it.examTypeCode}"
                            } ?: "Select Examination"
                            OutlinedTextField(
                                value = label,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Active Examination (auto-detected if QR matches)") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = examMenuExpanded) },
                                modifier = Modifier
                                    .menuAnchor()
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = examMenuExpanded,
                                onDismissRequest = { examMenuExpanded = false }
                            ) {
                                exams.forEach { ex ->
                                    DropdownMenuItem(
                                        text = { Text("${ex.subjectName} • ${GradeLevel.fromCode(ex.gradeLevelCode).displayName} • ${ex.termLabel} ${ex.examTypeCode}") },
                                        onClick = {
                                            selectedExam = ex
                                            examMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (scanError != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = scanError!!,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Camera Viewport
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .background(Color.Black, RoundedCornerShape(16.dp))
                    ) {
                        if (hasCameraPermission) {
                            val lastAnalyzedMs = remember { mutableLongStateOf(0L) }
                            AndroidView(
                                factory = { ctx ->
                                    val previewView = PreviewView(ctx).apply {
                                        scaleType = PreviewView.ScaleType.FILL_CENTER
                                    }
                                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                                    cameraProviderFuture.addListener({
                                        val cameraProvider = cameraProviderFuture.get()
                                        val preview = Preview.Builder().build().also {
                                            it.surfaceProvider = previewView.surfaceProvider
                                        }
                                        val capture = ImageCapture.Builder()
                                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                                            .build()
                                        val analysis = ImageAnalysis.Builder()
                                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                            .build()
                                        analysis.setAnalyzer(analysisExecutor) { proxy ->
                                            val now = System.currentTimeMillis()
                                            if (now - lastAnalyzedMs.longValue >= 450L) {
                                                lastAnalyzedMs.longValue = now
                                                val bmp = proxy.toBitmap()
                                                val rotated = rotateBitmapIfNeeded(bmp, proxy.imageInfo.rotationDegrees)
                                                val status = OmrScannerEngine.inspectLiveFrame(rotated)
                                                if (rotated !== bmp) bmp.recycle()
                                                liveStatus = status
                                            }
                                            proxy.close()
                                        }

                                        runCatching {
                                            cameraProvider.unbindAll()
                                            val cam = cameraProvider.bindToLifecycle(
                                                lifecycleOwner,
                                                CameraSelector.DEFAULT_BACK_CAMERA,
                                                preview,
                                                capture,
                                                analysis
                                            )
                                            boundCamera = cam
                                            imageCapture = capture
                                        }
                                    }, ContextCompat.getMainExecutor(ctx))
                                    previewView
                                },
                                modifier = Modifier.fillMaxSize()
                            )

                            // A4 Alignment Reticle Overlay
                            val guideColor = when (liveStatus.alignmentStatus) {
                                AlignmentStatus.ALIGNED_4_CORNERS -> Color(0xFF22C55E)
                                AlignmentStatus.ESTIMATED_3_CORNERS -> Color(0xFFF59E0B)
                                AlignmentStatus.NOT_FOUND -> Color.White.copy(alpha = 0.85f)
                            }
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val padW = size.width * 0.08f
                                val padH = size.height * 0.06f
                                val rectW = size.width - padW * 2f
                                val rectH = size.height - padH * 2f
                                drawRect(
                                    color = guideColor.copy(alpha = 0.45f),
                                    topLeft = Offset(padW, padH),
                                    size = Size(rectW, rectH),
                                    style = Stroke(width = 3f)
                                )
                                val cornerLen = 36f
                                val stroke = Stroke(width = 7f)
                                // TL
                                drawLine(guideColor, Offset(padW, padH), Offset(padW + cornerLen, padH), strokeWidth = 7f)
                                drawLine(guideColor, Offset(padW, padH), Offset(padW, padH + cornerLen), strokeWidth = 7f)
                                // TR
                                drawLine(guideColor, Offset(padW + rectW, padH), Offset(padW + rectW - cornerLen, padH), strokeWidth = 7f)
                                drawLine(guideColor, Offset(padW + rectW, padH), Offset(padW + rectW, padH + cornerLen), strokeWidth = 7f)
                                // BL
                                drawLine(guideColor, Offset(padW, padH + rectH), Offset(padW + cornerLen, padH + rectH), strokeWidth = 7f)
                                drawLine(guideColor, Offset(padW, padH + rectH), Offset(padW, padH + rectH - cornerLen), strokeWidth = 7f)
                                // BR
                                drawLine(guideColor, Offset(padW + rectW, padH + rectH), Offset(padW + rectW - cornerLen, padH + rectH), strokeWidth = 7f)
                                drawLine(guideColor, Offset(padW + rectW, padH + rectH), Offset(padW + rectW, padH + rectH - cornerLen), strokeWidth = 7f)
                            }

                            // Live wrong-paper check in preview HUD
                            val liveExamLookup = remember(exams) { exams.associateBy { it.id } }
                            val liveMismatch = remember(liveStatus.qrPayload, selectedExam, liveExamLookup) {
                                SheetCodeGenerator.detectExamMismatch(
                                    expectedExam = selectedExam,
                                    qrPayload = liveStatus.qrPayload,
                                    detectedExam = liveStatus.qrPayload?.let { liveExamLookup[it.examId] }
                                )
                            }

                            // Top live HUD status pill
                            Surface(
                                color = if (liveMismatch != null) Color(0xFFB91C1C).copy(alpha = 0.92f)
                                else Color.Black.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = if (liveMismatch != null) {
                                        "WRONG PAPER: ${liveMismatch.detectedExam?.subjectName ?: liveMismatch.scannedSheetCode} detected!"
                                    } else {
                                        "${liveStatus.cornersFoundCount}/4 Corners • ${liveStatus.guidanceMessage}"
                                    },
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (liveMismatch != null) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }

                            // Torch toggle
                            IconButton(
                                onClick = {
                                    torchEnabled = !torchEnabled
                                    boundCamera?.cameraControl?.enableTorch(torchEnabled)
                                },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                    contentDescription = "Toggle flash",
                                    tint = Color.White
                                )
                            }
                        } else {
                            // Camera permission rationale
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    Icons.Default.CameraAlt,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = "Camera permission is required to scan printed answer sheets.",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(Modifier.height(14.dp))
                                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                                    Text("Allow Camera Access")
                                }
                            }
                        }

                        if (isProcessingCapture) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.6f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(color = Color.White)
                                    Spacer(Modifier.height(8.dp))
                                    Text("Detecting corners & bubbles...", color = Color.White)
                                }
                            }
                        }
                    }

                    // Bottom Capture & Photo Import Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("import_sheet_photo_button")
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Import Photo")
                        }

                        Button(
                            onClick = {
                                val cap = imageCapture ?: return@Button
                                isProcessingCapture = true
                                scanError = null
                                cap.takePicture(
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageCapturedCallback() {
                                        override fun onCaptureSuccess(image: ImageProxy) {
                                            val rawBmp = image.toBitmap()
                                            val rotBmp = rotateBitmapIfNeeded(rawBmp, image.imageInfo.rotationDegrees)
                                            image.close()
                                            scope.launch { handleScannedBitmap(rotBmp) }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            isProcessingCapture = false
                                            scanError = "Capture failed: ${exception.message}"
                                        }
                                    }
                                )
                            },
                            enabled = hasCameraPermission && !isProcessingCapture,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("capture_sheet_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen)
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (scanMode == ScanMode.ANSWER_KEY) "Scan AS_KEY Sheet"
                                else "Scan Answer Sheet",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }

                    // Batch queue summary strip
                    if (scanMode == ScanMode.BATCH && batchHistory.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Batch Scanned This Session (${batchHistory.size}):",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                batchHistory.take(3).forEach { b ->
                                    Text(
                                        text = "${b.sheetCode} • ${b.learnerName} → ${b.scoreText}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = MonoFontFamily
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val activeMismatch = pendingSession?.mismatchWarning
    if (showMismatchDialog && activeMismatch != null) {
        AlertDialog(
            onDismissRequest = {
                showMismatchDialog = false
            },
            icon = {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Wrong Test Paper Scanned!") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(activeMismatch.reason)
                    Text(
                        text = if (activeMismatch.detectedExam != null) {
                            "Do you want to proceed and score this paper under ${activeMismatch.detectedExam.subjectName}, or cancel and scan another paper?"
                        } else {
                            "Do you want to proceed with this scanned paper anyway, or cancel and scan the correct paper?"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        mismatchProceedConfirmed = true
                        showMismatchDialog = false
                        activeMismatch.detectedExam?.let { detected ->
                            selectedExam = detected
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen),
                    modifier = Modifier.testTag("mismatch_proceed_button")
                ) {
                    Text("Proceed Anyway")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        showMismatchDialog = false
                        pendingSession = null
                    },
                    modifier = Modifier.testTag("mismatch_cancel_button")
                ) {
                    Text("Cancel / Rescan")
                }
            }
        )
    }

    if (showInstructionsDialog) {
        AlertDialog(
            onDismissRequest = { showInstructionsDialog = false },
            title = { Text("OMR Scanning Tips for Best Accuracy") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1. Place the A4 printed sheet on a flat, contrasting dark desk or table.")
                    Text("2. Ensure bright, even lighting without harsh shadows across the bubbles.")
                    Text("3. Hold the phone parallel ~30–40 cm above the sheet so all 4 corner square markers fit inside the frame.")
                    Text("4. Remind learners to shade circles completely with a dark #2 pencil or black/blue pen.")
                    Text("5. Any lightly shaded, erased, or double-marked items will be flagged for your manual verification before saving.")
                }
            },
            confirmButton = {
                Button(onClick = { showInstructionsDialog = false }) { Text("Got It") }
            }
        )
    }
}

@Composable
private fun VerificationReviewPanel(
    session: PendingVerificationSession,
    editableItems: List<DetectedItemAnswer>,
    duplicateConfirmed: Boolean,
    mismatchProceedConfirmed: Boolean,
    onConfirmDuplicateOverwrite: () -> Unit,
    onConfirmMismatchProceed: () -> Unit,
    onGoAnswerKey: (Long) -> Unit,
    onUpdateItemAnswer: (Int, String?) -> Unit,
    onRetake: () -> Unit,
    onConfirmAndSave: () -> Unit
) {
    val flaggedCount = editableItems.count { it.reviewReason != ReviewReason.NONE && !it.manuallyVerified }
    val mcqLabels = OmrSheetLayout.mcqLabels(session.exam.mcqChoicesCount)
    val tfLabels = OmrSheetLayout.tfLabels()

    // Sort flagged items first for fast teacher verification, followed by remaining items
    val indexedItems = editableItems.mapIndexed { idx, item -> idx to item }
        .sortedByDescending { (_, item) -> item.reviewReason != ReviewReason.NONE && !item.manuallyVerified }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 820.dp)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Sheet Identification Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (session.isAnswerKeySheet) "OFFICIAL ANSWER KEY (AS_KEY)"
                        else session.matchedSheet?.learnerNameSnapshot ?: "Sheet ${session.sheetCode}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = session.sheetCode,
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.labelLarge,
                        color = NavyPrimary
                    )
                }
                Text(
                    text = "${session.exam.subjectName} • ${GradeLevel.fromCode(session.exam.gradeLevelCode).displayName} • ${session.exam.termLabel} ${session.exam.examTypeCode}",
                    style = MaterialTheme.typography.bodySmall
                )
                if (flaggedCount > 0) {
                    Text(
                        text = "$flaggedCount item(s) flagged for verification (light/multiple/unclear). Tap to confirm below.",
                        style = MaterialTheme.typography.labelMedium,
                        color = AccentAmber,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        text = "All ${editableItems.size} items verified cleanly. Review preview and confirm.",
                        style = MaterialTheme.typography.labelMedium,
                        color = SchoolGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Wrong test paper warning card (until teacher explicitly confirms to proceed)
        if (session.mismatchWarning != null && !mismatchProceedConfirmed) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("wrong_paper_warning_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Wrong Test Paper Detected!",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = session.mismatchWarning.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onRetake) { Text("Cancel / Scan Another") }
                        Button(
                            onClick = onConfirmMismatchProceed,
                            colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen)
                        ) { Text("Proceed Anyway") }
                    }
                }
            }
        }

        // Missing answer key notice (when teacher proceeds onto a paper whose exam has no answer key yet)
        if (!session.isAnswerKeySheet && !session.hasAnswerKey && (session.mismatchWarning == null || mismatchProceedConfirmed)) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
                border = BorderStroke(1.dp, AccentAmber)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Answer Key Required for ${session.exam.subjectName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = AccentAmber
                    )
                    Text(
                        text = "Set up the answer key for this examination before saving learner scores.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Button(
                        onClick = { onGoAnswerKey(session.exam.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                    ) {
                        Text("Set Up Answer Key")
                    }
                }
            }
        }

        // Duplicate sheet guard
        if (session.existingDuplicate != null && !duplicateConfirmed) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Duplicate Sheet Detected (${session.sheetCode})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = "This sheet already has a recorded score (${session.existingDuplicate.correctCount}/${session.existingDuplicate.totalItems}). To prevent accidental duplicate entries, confirm if you intend to replace it as a rescan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onRetake) { Text("Discard & Skip") }
                        Button(
                            onClick = onConfirmDuplicateOverwrite,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) { Text("Allow Rescan Update") }
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Rectified Sheet Preview Image
            session.omrOutput.rectifiedPreviewBitmap?.let { bmp ->
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(
                                text = "Perspective-Corrected Sheet & Detected Marks (Green = Clear, Amber = Flagged)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Rectified scanned answer sheet preview",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(260.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }
                }
            }

            itemsIndexed(indexedItems, key = { _, pair -> pair.second.itemNumber }) { _, (origIdx, item) ->
                val isFlagged = item.reviewReason != ReviewReason.NONE && !item.manuallyVerified
                val choices = if (item.questionType == QuestionType.MCQ) mcqLabels else tfLabels
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isFlagged) Color(0xFFFFFBEB) else MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isFlagged) AccentAmber else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Item #${item.itemNumber}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (item.reviewReason != ReviewReason.NONE) {
                                Text(
                                    text = if (item.manuallyVerified) "Verified (${item.selectedAnswer ?: "Blank"})"
                                    else "Flagged: ${item.reviewReason.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (item.manuallyVerified) SchoolGreen else AccentAmber,
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Text(
                                    text = item.selectedAnswer ?: "Blank",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SchoolGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            choices.forEach { opt ->
                                FilterChip(
                                    selected = item.selectedAnswer == opt,
                                    onClick = { onUpdateItemAnswer(origIdx, opt) },
                                    label = { Text(opt) }
                                )
                            }
                            FilterChip(
                                selected = item.selectedAnswer == null,
                                onClick = { onUpdateItemAnswer(origIdx, null) },
                                label = { Text("Blank") }
                            )
                        }
                    }
                }
            }
        }

        val canConfirm = (session.existingDuplicate == null || duplicateConfirmed) &&
            (session.mismatchWarning == null || mismatchProceedConfirmed) &&
            (session.isAnswerKeySheet || session.hasAnswerKey)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onRetake,
                modifier = Modifier.height(50.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Retake")
            }
            Button(
                onClick = onConfirmAndSave,
                enabled = canConfirm,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("confirm_scan_score_button"),
                colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen)
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (session.isAnswerKeySheet) "Confirm & Save AS_KEY"
                    else "Confirm & Save Score"
                )
            }
        }
    }
}

private fun rotateBitmapIfNeeded(bitmap: Bitmap, rotationDegrees: Int): Bitmap {
    if (rotationDegrees == 0) return bitmap
    val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}
