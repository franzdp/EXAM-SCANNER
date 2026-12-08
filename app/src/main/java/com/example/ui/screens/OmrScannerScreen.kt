package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Size as AndroidSize
import android.view.Surface
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private data class PendingVerificationSession(
    val exam: ExamEntity,
    val sheetCode: String,
    val matchedSheet: AnswerSheetEntity?,
    val resolvedLearnerName: String? = null,
    val isAnswerKeySheet: Boolean,
    val hasAnswerKey: Boolean,
    val mismatchWarning: SheetCodeGenerator.ExamMismatchWarning?,
    val omrOutput: OmrScanOutput,
    val existingDuplicate: ScanResultEntity?
)

private data class BatchScannedItem(
    val sheetCode: String,
    val learnerName: String,
    val scoreText: String,
    val resultId: Long = 0L
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OmrScannerScreen(
    viewModel: MainViewModel,
    initialExamId: Long,
    initialModeName: String,
    initialRescanSheetCode: String = "",
    onBack: () -> Unit,
    onGoAnswerKey: (Long) -> Unit,
    onIndividualResultSaved: (Long) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val exams by viewModel.exams.collectAsStateWithLifecycle()
    val allSheets by viewModel.allSheets.collectAsStateWithLifecycle()
    val learners by viewModel.learners.collectAsStateWithLifecycle()

    var scanMode by remember {
        mutableStateOf(
            runCatching { ScanMode.valueOf(initialModeName) }.getOrDefault(ScanMode.INDIVIDUAL)
        )
    }
    var selectedExam by remember { mutableStateOf<ExamEntity?>(null) }
    var showModeExamDialog by remember { mutableStateOf(false) }

    LaunchedEffect(exams, initialExamId) {
        if (initialExamId > 0L && selectedExam == null && exams.isNotEmpty()) {
            selectedExam = exams.firstOrNull { it.id == initialExamId }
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
    var userManualTorch by remember { mutableStateOf<Boolean?>(null) }
    var autoTorchActivated by remember { mutableStateOf(false) }
    var autoScanEnabled by remember { mutableStateOf(true) }
    var lowLightStreak by remember { mutableIntStateOf(0) }
    var stableClearFrames by remember { mutableIntStateOf(0) }
    var lastAutoCaptureAtMs by remember { mutableLongStateOf(0L) }
    var activeRescanSheetCode by remember { mutableStateOf(initialRescanSheetCode) }

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var focusIndicatorOffset by remember { mutableStateOf<Offset?>(null) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    DisposableEffect(boundCamera) {
        onDispose {
            if (autoTorchActivated) {
                boundCamera?.cameraControl?.enableTorch(false)
            }
        }
    }

    LaunchedEffect(focusIndicatorOffset) {
        if (focusIndicatorOffset != null) {
            delay(900L)
            focusIndicatorOffset = null
        }
    }

    var liveStatus by remember {
        mutableStateOf(
            LiveFramePreviewStatus(
                qrPayload = null,
                cornersFoundCount = 0,
                alignmentStatus = AlignmentStatus.NOT_FOUND,
                guidanceMessage = "Fit all 4 corner squares inside the A4 frame"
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

    // Live wrong-paper detection shared by HUD + auto-capture guard
    val liveDetectedExam = remember(liveStatus.qrPayload, selectedExam, exams, allSheets, learners) {
        SheetCodeGenerator.resolveExamForQr(
            qrPayload = liveStatus.qrPayload,
            exams = exams,
            preferredExam = selectedExam,
            allSheets = allSheets,
            learners = learners
        )
    }
    val liveMismatch = remember(liveStatus.qrPayload, selectedExam, liveDetectedExam) {
        SheetCodeGenerator.detectExamMismatch(
            expectedExam = selectedExam,
            qrPayload = liveStatus.qrPayload,
            detectedExam = liveDetectedExam
        )
    }

    BackHandler(enabled = pendingSession != null) {
        pendingSession = null
        showMismatchDialog = false
    }

    suspend fun handleScannedBitmap(bitmap: Bitmap) {
        isProcessingCapture = true
        scanError = null
        val examLookupMap = exams.associateBy { it.id }
        val currentPreferredExam = selectedExam
        val qrResolver: (SheetCodeGenerator.ParsedQrPayload) -> ExamEntity? = { payload ->
            SheetCodeGenerator.resolveExamForQr(
                qrPayload = payload,
                exams = exams,
                preferredExam = currentPreferredExam,
                allSheets = allSheets,
                learners = learners
            )
        }
        val output = withContext(Dispatchers.Default) {
            OmrScannerEngine.processSheetBitmap(
                sourceBitmap = bitmap,
                knownExam = currentPreferredExam,
                examLookup = { id -> examLookupMap[id] },
                sensitivity = settings.scanSensitivity,
                qrExamResolver = qrResolver
            )
        }
        if (!output.success) {
            scanError = output.errorMessage ?: "Unable to read answer sheet."
            isProcessingCapture = false
            return
        }

        val qrMatchedExam = output.qrPayload?.let(qrResolver)
        if (currentPreferredExam == null && output.qrPayload == null) {
            scanError = "Could not read the sheet QR code to auto-identify the examination. Keep the top-right QR code visible or tap the top bar to select an exam."
            isProcessingCapture = false
            return
        }
        if (currentPreferredExam == null && output.qrPayload != null && qrMatchedExam == null) {
            scanError = "Scanned sheet (${output.qrPayload.sheetCode}, Examination #${output.qrPayload.examId}) does not match any examination on this device."
            isProcessingCapture = false
            return
        }

        val mismatchWarning = SheetCodeGenerator.detectExamMismatch(
            expectedExam = currentPreferredExam,
            qrPayload = output.qrPayload,
            detectedExam = qrMatchedExam
        )

        val resolvedExam = qrMatchedExam ?: currentPreferredExam
        if (resolvedExam == null) {
            scanError = "Could not determine which examination this sheet belongs to."
            isProcessingCapture = false
            return
        }

        val cleanSheetCode = (output.qrPayload?.sheetCode
            ?: if (scanMode == ScanMode.ANSWER_KEY) SheetCodeGenerator.ANSWER_KEY_CODE else "MANUAL_SCAN").trim()
        val sheetCode = cleanSheetCode
        val isKeySheet = scanMode == ScanMode.ANSWER_KEY ||
            sheetCode.equals(SheetCodeGenerator.ANSWER_KEY_CODE, ignoreCase = true)

        val keyForResolvedExam = if (!isKeySheet) {
            viewModel.repository.getKeyForExam(resolvedExam.id)
        } else null
        val hasAnswerKey = isKeySheet || keyForResolvedExam != null

        if (!isKeySheet && !hasAnswerKey && mismatchWarning == null) {
            scanError = "Answer key for ${resolvedExam.subjectName} is not set yet. Complete the answer key before scanning learner sheets."
            isProcessingCapture = false
            return
        }

        val matchedSheet = viewModel.repository.getSheetByCode(resolvedExam.id, sheetCode)
        val resolvedLearner = if (!isKeySheet) {
            ScoringEngine.resolveSingleLearnerForScan(
                exam = resolvedExam,
                sheet = matchedSheet,
                sheetCode = sheetCode,
                allLearners = learners
            )
        } else null
        val resolvedLearnerName = resolvedLearner?.fullName
            ?: matchedSheet?.learnerNameSnapshot?.takeUnless { it.isBlank() }
        val existingDuplicate = if (!isKeySheet) {
            viewModel.repository.getExistingScanResult(resolvedExam.id, sheetCode)
        } else null

        val problemItems = output.detectedAnswers.filter {
            it.selectedAnswer == null || it.reviewReason != ReviewReason.NONE
        }
        val isExplicitRescan = activeRescanSheetCode.isNotBlank() &&
            sheetCode.equals(activeRescanSheetCode, ignoreCase = true)
        val canAutoRecordCleanSheet = mismatchWarning == null &&
            problemItems.isEmpty() &&
            (isKeySheet || hasAnswerKey) &&
            (existingDuplicate == null || isExplicitRescan)

        if (canAutoRecordCleanSheet) {
            if (autoTorchActivated) {
                boundCamera?.cameraControl?.enableTorch(false)
                torchEnabled = false
                autoTorchActivated = false
            }
            if (isKeySheet) {
                val keyMap = output.detectedAnswers.mapNotNull { item ->
                    item.selectedAnswer?.let { item.itemNumber to it }
                }.toMap()
                val ver = viewModel.saveAnswerKey(
                    exam = resolvedExam,
                    answers = keyMap,
                    source = "Auto-Scanned AS_KEY",
                    revisionNote = "Extracted clearly via OMR camera scan"
                )
                Toast.makeText(context, "Answer Key v$ver saved automatically!", Toast.LENGTH_LONG).show()
                isProcessingCapture = false
                onGoAnswerKey(resolvedExam.id)
                return
            } else {
                val savedId = viewModel.saveScanResult(
                    exam = resolvedExam,
                    sheet = matchedSheet,
                    sheetCode = sheetCode,
                    detectedAnswers = output.detectedAnswers,
                    wasManuallyCorrected = false,
                    isRescanOverwrite = existingDuplicate != null
                )
                val savedRec = viewModel.repository.getExistingScanResult(resolvedExam.id, sheetCode)
                val scoreTxt = if (savedRec != null) {
                    "${savedRec.correctCount}/${savedRec.totalItems} (${ScoringEngine.formatPercent(savedRec.percentage)})"
                } else "Recorded"
                activeRescanSheetCode = ""

                if (scanMode == ScanMode.BATCH) {
                    batchHistory.add(
                        0,
                        BatchScannedItem(
                            sheetCode = sheetCode,
                            learnerName = resolvedLearnerName ?: sheetCode,
                            scoreText = scoreTxt,
                            resultId = savedId
                        )
                    )
                    Toast.makeText(
                        context,
                        "Checked & recorded ${resolvedLearnerName ?: sheetCode}: $scoreTxt",
                        Toast.LENGTH_SHORT
                    ).show()
                    lastAutoCaptureAtMs = System.currentTimeMillis()
                    isProcessingCapture = false
                    return
                } else {
                    Toast.makeText(
                        context,
                        if (existingDuplicate != null) "Rescan score updated: $scoreTxt" else "Checked & recorded: $scoreTxt",
                        Toast.LENGTH_SHORT
                    ).show()
                    isProcessingCapture = false
                    onIndividualResultSaved(savedId)
                    return
                }
            }
        }

        // Issues detected (blank and/or double entry / light / unclear) or mismatch/duplicate -> show answer sheet for manual validation
        if (autoTorchActivated) {
            boundCamera?.cameraControl?.enableTorch(false)
            torchEnabled = false
            autoTorchActivated = false
        }
        editableItems.clear()
        editableItems.addAll(output.detectedAnswers)
        duplicateRescanConfirmed = isExplicitRescan
        mismatchProceedConfirmed = false
        showMismatchDialog = mismatchWarning != null
        anyManualCorrectionMade = false

        pendingSession = PendingVerificationSession(
            exam = resolvedExam,
            sheetCode = sheetCode,
            matchedSheet = matchedSheet,
            resolvedLearnerName = resolvedLearnerName,
            isAnswerKeySheet = isKeySheet,
            hasAnswerKey = hasAnswerKey,
            mismatchWarning = mismatchWarning,
            omrOutput = output,
            existingDuplicate = existingDuplicate
        )
        isProcessingCapture = false
    }

    fun triggerCameraCapture() {
        val cap = imageCapture ?: return
        if (isProcessingCapture) return
        isProcessingCapture = true
        scanError = null
        cap.takePicture(
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val rotDeg = image.imageInfo.rotationDegrees
                    val rawBmp = image.toBitmap()
                    image.close()
                    val pvW = previewViewRef?.width ?: 0
                    val pvH = previewViewRef?.height ?: 0
                    scope.launch {
                        val preparedBmp = withContext(Dispatchers.Default) {
                            val rotBmp = rotateBitmapIfNeeded(rawBmp, rotDeg)
                            if (rotBmp !== rawBmp) rawBmp.recycle()
                            val cropped = cropToVisibleViewport(rotBmp, pvW, pvH)
                            if (cropped !== rotBmp) rotBmp.recycle()
                            cropped
                        }
                        handleScannedBitmap(preparedBmp)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    isProcessingCapture = false
                    scanError = "Capture failed: ${exception.message}"
                }
            }
        )
    }

    // Automatic low-light flashlight activation + automatic clear-sheet capture
    LaunchedEffect(
        liveStatus,
        boundCamera,
        autoScanEnabled,
        isProcessingCapture,
        pendingSession,
        showModeExamDialog,
        showInstructionsDialog,
        liveMismatch,
        hasCameraPermission
    ) {
        if (!hasCameraPermission || pendingSession != null || showModeExamDialog || showInstructionsDialog) {
            stableClearFrames = 0
            lowLightStreak = 0
            return@LaunchedEffect
        }

        // Auto light when dark
        val cam = boundCamera
        if (userManualTorch == null && cam != null && cam.cameraInfo.hasFlashUnit()) {
            if (!torchEnabled && liveStatus.meanLuminance < 88f) {
                lowLightStreak++
                if (lowLightStreak >= 2) {
                    cam.cameraControl.enableTorch(true)
                    torchEnabled = true
                    autoTorchActivated = true
                    lowLightStreak = 0
                }
            } else if (liveStatus.meanLuminance >= 102f) {
                lowLightStreak = 0
            }
        }

        // Auto capture when 4 corners + QR + clear frame
        val canAutoCapture = autoScanEnabled &&
            !isProcessingCapture &&
            liveStatus.cornersFoundCount == 4 &&
            liveStatus.qrPayload != null &&
            liveStatus.isClearFrame &&
            liveMismatch == null

        if (canAutoCapture) {
            stableClearFrames++
            val now = System.currentTimeMillis()
            if (stableClearFrames >= 2 && (now - lastAutoCaptureAtMs) > 2600L) {
                lastAutoCaptureAtMs = now
                stableClearFrames = 0
                triggerCameraCapture()
            }
        } else {
            stableClearFrames = 0
        }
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

    if (exams.isEmpty() || pendingSession != null) {
        Scaffold(
            topBar = {
                SchoolTopBar(
                    title = "OMR Answer Sheet Scanner",
                    subtitle = scanMode.displayName,
                    onBack = {
                        if (pendingSession != null) {
                            pendingSession = null
                            showMismatchDialog = false
                        } else {
                            onBack()
                        }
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
                } else {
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
                                                learnerName = session.resolvedLearnerName ?: session.sheetCode,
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
                }
            }
        }
    } else {
        // FULL-SCREEN LIVE CAMERA SCANNER WITH PORTRAIT A4 SCANNING AREA
        val density = LocalDensity.current
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (hasCameraPermission) {
                val lastAnalyzedMs = remember { mutableLongStateOf(0L) }
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        }
                        previewViewRef = previewView
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                        cameraProviderFuture.addListener({
                            val cameraProvider = cameraProviderFuture.get()
                            val res4x3Selector = ResolutionSelector.Builder()
                                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                                .build()
                            val analysisResSelector = ResolutionSelector.Builder()
                                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                                .setResolutionStrategy(
                                    ResolutionStrategy(
                                        AndroidSize(1280, 960),
                                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                    )
                                )
                                .build()

                            val targetRotation = previewView.display?.rotation ?: Surface.ROTATION_0
                            val preview = Preview.Builder()
                                .setResolutionSelector(res4x3Selector)
                                .setTargetRotation(targetRotation)
                                .build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                            val capture = ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                                .setResolutionSelector(res4x3Selector)
                                .setTargetRotation(targetRotation)
                                .build()
                            val analysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .setResolutionSelector(analysisResSelector)
                                .setTargetRotation(targetRotation)
                                .build()

                            analysis.setAnalyzer(analysisExecutor) { proxy ->
                                try {
                                    val now = System.currentTimeMillis()
                                    if (now - lastAnalyzedMs.longValue >= 350L) {
                                        lastAnalyzedMs.longValue = now
                                        val bmp = proxy.toBitmap()
                                        val rotated = rotateBitmapIfNeeded(bmp, proxy.imageInfo.rotationDegrees)
                                        if (rotated !== bmp) bmp.recycle()
                                        val framed = cropToVisibleViewport(
                                            bitmap = rotated,
                                            viewWidth = previewView.width,
                                            viewHeight = previewView.height
                                        )
                                        if (framed !== rotated) rotated.recycle()
                                        val status = OmrScannerEngine.inspectLiveFrame(framed)
                                        framed.recycle()
                                        liveStatus = status
                                    }
                                } finally {
                                    proxy.close()
                                }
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

                                // Trigger initial center autofocus for crisp paper detail
                                previewView.post {
                                    if (previewView.width > 0 && previewView.height > 0) {
                                        val pt = previewView.meteringPointFactory.createPoint(
                                            previewView.width * 0.5f,
                                            previewView.height * 0.5f
                                        )
                                        val action = FocusMeteringAction.Builder(
                                            pt,
                                            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                                        )
                                            .setAutoCancelDuration(4, TimeUnit.SECONDS)
                                            .build()
                                        cam.cameraControl.startFocusAndMetering(action)
                                    }
                                }
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(boundCamera, previewViewRef) {
                            detectTapGestures { offset ->
                                focusIndicatorOffset = offset
                                val cam = boundCamera
                                val pv = previewViewRef
                                if (cam != null && pv != null) {
                                    val pt = pv.meteringPointFactory.createPoint(offset.x, offset.y)
                                    val action = FocusMeteringAction.Builder(
                                        pt,
                                        FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                                    )
                                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                        .build()
                                    cam.cameraControl.startFocusAndMetering(action)
                                }
                            }
                        }
                )

                // Portrait A4 Aspect Ratio (595 : 842) Scanning Area Overlay
                val guideColor = when (liveStatus.alignmentStatus) {
                    AlignmentStatus.ALIGNED_4_CORNERS -> Color(0xFF22C55E)
                    AlignmentStatus.ESTIMATED_3_CORNERS -> Color(0xFFF59E0B)
                    AlignmentStatus.NOT_FOUND -> Color.White.copy(alpha = 0.92f)
                }
                val topReservePx = with(density) { 120.dp.toPx() }
                val bottomReservePx = with(density) { 100.dp.toPx() }

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val a4Aspect = OmrSheetLayout.PAGE_WIDTH / OmrSheetLayout.PAGE_HEIGHT // 595 / 842 ≈ 0.70665
                    val availW = size.width * 0.92f
                    val availH = (size.height - topReservePx - bottomReservePx).coerceAtLeast(size.height * 0.54f)

                    var rectW = availW
                    var rectH = rectW / a4Aspect
                    if (rectH > availH) {
                        rectH = availH
                        rectW = rectH * a4Aspect
                    }
                    val left = (size.width - rectW) / 2f
                    val top = topReservePx + (availH - rectH) / 2f
                    val right = left + rectW
                    val bottom = top + rectH

                    // Dim outside the portrait A4 scanning area
                    val scrimColor = Color.Black.copy(alpha = 0.44f)
                    if (top > 0f) {
                        drawRect(scrimColor, topLeft = Offset.Zero, size = Size(size.width, top))
                    }
                    if (bottom < size.height) {
                        drawRect(scrimColor, topLeft = Offset(0f, bottom), size = Size(size.width, size.height - bottom))
                    }
                    if (left > 0f) {
                        drawRect(scrimColor, topLeft = Offset(0f, top), size = Size(left, rectH))
                    }
                    if (right < size.width) {
                        drawRect(scrimColor, topLeft = Offset(right, top), size = Size(size.width - right, rectH))
                    }

                    // A4 outer perimeter frame
                    drawRect(
                        color = guideColor.copy(alpha = 0.55f),
                        topLeft = Offset(left, top),
                        size = Size(rectW, rectH),
                        style = Stroke(width = 2.5f)
                    )

                    // Bold corner brackets
                    val bracketLen = rectW * 0.085f
                    val bracketWidth = 7f
                    // TL
                    drawLine(guideColor, Offset(left, top), Offset(left + bracketLen, top), strokeWidth = bracketWidth)
                    drawLine(guideColor, Offset(left, top), Offset(left, top + bracketLen), strokeWidth = bracketWidth)
                    // TR
                    drawLine(guideColor, Offset(right, top), Offset(right - bracketLen, top), strokeWidth = bracketWidth)
                    drawLine(guideColor, Offset(right, top), Offset(right, top + bracketLen), strokeWidth = bracketWidth)
                    // BL
                    drawLine(guideColor, Offset(left, bottom), Offset(left + bracketLen, bottom), strokeWidth = bracketWidth)
                    drawLine(guideColor, Offset(left, bottom), Offset(left, bottom - bracketLen), strokeWidth = bracketWidth)
                    // BR
                    drawLine(guideColor, Offset(right, bottom), Offset(right - bracketLen, bottom), strokeWidth = bracketWidth)
                    drawLine(guideColor, Offset(right, bottom), Offset(right, bottom - bracketLen), strokeWidth = bracketWidth)

                    // Exact printed fiducial target markers inside A4 guide (40/595, 40/842, etc.)
                    val fidSizeW = (OmrSheetLayout.FIDUCIAL_HALF_SIZE * 2f / OmrSheetLayout.PAGE_WIDTH) * rectW
                    val fidSizeH = (OmrSheetLayout.FIDUCIAL_HALF_SIZE * 2f / OmrSheetLayout.PAGE_HEIGHT) * rectH
                    val fiducials = listOf(
                        OmrSheetLayout.TOP_LEFT_FIDUCIAL,
                        OmrSheetLayout.TOP_RIGHT_FIDUCIAL,
                        OmrSheetLayout.BOTTOM_LEFT_FIDUCIAL,
                        OmrSheetLayout.BOTTOM_RIGHT_FIDUCIAL
                    )
                    fiducials.forEach { fp ->
                        val fx = left + (fp.x / OmrSheetLayout.PAGE_WIDTH) * rectW
                        val fy = top + (fp.y / OmrSheetLayout.PAGE_HEIGHT) * rectH
                        drawRect(
                            color = guideColor.copy(alpha = 0.65f),
                            topLeft = Offset(fx - fidSizeW * 0.6f, fy - fidSizeH * 0.6f),
                            size = Size(fidSizeW * 1.2f, fidSizeH * 1.2f),
                            style = Stroke(width = 2.2f)
                        )
                    }

                    // Subtle Top-Right QR guide outline
                    val qrL = left + (OmrSheetLayout.QR_LEFT / OmrSheetLayout.PAGE_WIDTH) * rectW
                    val qrT = top + (OmrSheetLayout.QR_TOP / OmrSheetLayout.PAGE_HEIGHT) * rectH
                    val qrW = (OmrSheetLayout.QR_SIZE / OmrSheetLayout.PAGE_WIDTH) * rectW
                    val qrH = (OmrSheetLayout.QR_SIZE / OmrSheetLayout.PAGE_HEIGHT) * rectH
                    drawRect(
                        color = guideColor.copy(alpha = 0.45f),
                        topLeft = Offset(qrL, qrT),
                        size = Size(qrW, qrH),
                        style = Stroke(width = 2.0f)
                    )

                    // Tap-to-focus ring
                    focusIndicatorOffset?.let { pt ->
                        drawCircle(
                            color = Color(0xFFFACC15),
                            radius = 42f,
                            center = pt,
                            style = Stroke(width = 3.5f)
                        )
                    }
                }

                // Floating Top HUD Bar + Live Status
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White
                            )
                        }

                        Surface(
                            color = Color.Black.copy(alpha = 0.62f),
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp)
                                .clickable { showModeExamDialog = true }
                                .testTag("scanner_exam_mode_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedExam?.let {
                                            "${it.subjectName} • ${GradeLevel.fromCode(it.gradeLevelCode).displayName}"
                                        } ?: "Auto-Detect Exam (All Tests)",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${scanMode.displayName} • ${if (selectedExam == null) "Identifies test via QR" else "Tap to change"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.78f),
                                        maxLines = 1
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = "Change exam or scan mode",
                                    tint = Color.White
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            IconButton(
                                onClick = {
                                    val next = !torchEnabled
                                    torchEnabled = next
                                    userManualTorch = next
                                    autoTorchActivated = false
                                    boundCamera?.cameraControl?.enableTorch(next)
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                    contentDescription = "Toggle flash",
                                    tint = if (torchEnabled) Color(0xFFFACC15) else Color.White
                                )
                            }
                            IconButton(
                                onClick = { showInstructionsDialog = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.HelpOutline,
                                    contentDescription = "Scanning Instructions",
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    // Live alignment, Auto-Light & Auto-Scan status pill
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = when {
                                liveMismatch != null -> Color(0xFFB91C1C).copy(alpha = 0.92f)
                                liveStatus.alignmentStatus == AlignmentStatus.ALIGNED_4_CORNERS && liveStatus.qrPayload != null ->
                                    Color(0xFF15803D).copy(alpha = 0.88f)
                                else -> Color.Black.copy(alpha = 0.72f)
                            },
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Text(
                                text = when {
                                    liveMismatch != null ->
                                        "WRONG PAPER: ${liveMismatch.detectedExam?.subjectName ?: liveMismatch.scannedSheetCode} detected!"
                                    selectedExam == null && liveDetectedExam != null && liveStatus.qrPayload != null ->
                                        "${liveDetectedExam.subjectName} (${GradeLevel.fromCode(liveDetectedExam.gradeLevelCode).displayName}) • ${liveStatus.cornersFoundCount}/4 Corners"
                                    else ->
                                        "${liveStatus.cornersFoundCount}/4 Corners • ${liveStatus.guidanceMessage}"
                                },
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                        Surface(
                            color = if (autoScanEnabled) SchoolGreen.copy(alpha = 0.88f) else Color.Black.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.clickable { autoScanEnabled = !autoScanEnabled }
                        ) {
                            Text(
                                text = if (autoScanEnabled) "Auto-Scan ON" else "Manual",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (scanError != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.95f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                                IconButton(
                                    onClick = { scanError = null },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Dismiss error",
                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                    }
                }

                // Floating Bottom Capture & Photo Import Dock
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (scanMode == ScanMode.BATCH && batchHistory.isNotEmpty()) {
                        val lastItem = batchHistory.first()
                        Surface(
                            color = Color.Black.copy(alpha = 0.82f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFF4ADE80).copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Recorded (#${batchHistory.size}): ${lastItem.learnerName}",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${lastItem.sheetCode} • ${lastItem.scoreText}",
                                        color = Color(0xFF4ADE80),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (lastItem.resultId > 0L) {
                                    OutlinedButton(
                                        onClick = { onIndividualResultSaved(lastItem.resultId) },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                                        modifier = Modifier.height(36.dp)
                                    ) {
                                        Text("Score", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        activeRescanSheetCode = lastItem.sheetCode
                                        lastAutoCaptureAtMs = 0L
                                        Toast.makeText(
                                            context,
                                            "Ready to rescan ${lastItem.sheetCode} to validate score",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFACC15)),
                                    border = BorderStroke(1.dp, Color(0xFFFACC15).copy(alpha = 0.7f)),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Text("Rescan", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.60f),
                                contentColor = Color.White
                            ),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("import_sheet_photo_button")
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Photo")
                        }

                        Button(
                            onClick = { triggerCameraCapture() },
                            enabled = hasCameraPermission && !isProcessingCapture,
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .testTag("capture_sheet_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen)
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (scanMode == ScanMode.ANSWER_KEY) "Scan AS_KEY Sheet"
                                else "Scan Answer Sheet",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else {
                // Full-screen permission rationale with Back button
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(12.dp)
                        .size(48.dp)
                        .background(Color.White.copy(alpha = 0.12f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }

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
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Camera permission is required to scan printed answer sheets.",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        colors = ButtonDefaults.buttonColors(containerColor = SchoolGreen),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Allow Camera Access")
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Or Import Sheet Photo")
                    }
                }
            }

            if (isProcessingCapture) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White)
                        Spacer(Modifier.height(10.dp))
                        Text("Detecting corners, QR & bubbles...", color = Color.White)
                    }
                }
            }
        }
    }

    // Mode & Exam selector dialog (keeps full-screen camera uncluttered)
    if (showModeExamDialog) {
        AlertDialog(
            onDismissRequest = { showModeExamDialog = false },
            title = { Text("Scanner Mode & Examination") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Scan Mode", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ScanMode.entries.forEach { m ->
                            FilterChip(
                                selected = scanMode == m,
                                onClick = { scanMode = m; scanError = null },
                                label = { Text(m.displayName) }
                            )
                        }
                    }
                    Text(
                        "Examination Target",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    LazyColumn(
                        modifier = Modifier.height(230.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item(key = -1L) {
                            val isAuto = selectedExam == null
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedExam = null
                                        showModeExamDialog = false
                                    },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isAuto) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (isAuto) SchoolGreen else MaterialTheme.colorScheme.outline
                                )
                            ) {
                                Text(
                                    text = "Auto-Detect Exam via Sheet QR (All Tests)",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (isAuto) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isAuto) SchoolGreen else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        itemsIndexed(exams, key = { _, ex -> ex.id }) { _, ex ->
                            val isSelected = selectedExam?.id == ex.id
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedExam = ex
                                        showModeExamDialog = false
                                    },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) NavyPrimary else MaterialTheme.colorScheme.outline
                                )
                            ) {
                                val sec = if (ex.section.isNotBlank()) " • Sec. ${ex.section}" else ""
                                Text(
                                    text = "${ex.subjectName} • ${GradeLevel.fromCode(ex.gradeLevelCode).displayName}$sec • ${ex.termLabel} ${ex.examTypeCode}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showModeExamDialog = false }) { Text("Done") }
            }
        )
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
                    Text("1. Align the printed A4 sheet inside the portrait A4 frame on screen.")
                    Text("2. Match the 4 printed corner squares inside the 4 corner targets, and keep the top-right QR code visible.")
                    Text("3. Place the sheet flat under bright, even lighting (tap the screen to focus if blurry).")
                    Text("4. Remind learners to shade circles completely with a dark #2 pencil or black/blue pen.")
                    Text("5. Lightly shaded, erased, or double-marked items will be flagged for verification before saving.")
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
    val flaggedCount = editableItems.count {
        (it.selectedAnswer == null || it.reviewReason != ReviewReason.NONE) && !it.manuallyVerified
    }
    val mcqLabels = OmrSheetLayout.mcqLabels(session.exam.mcqChoicesCount)
    val tfLabels = OmrSheetLayout.tfLabels()

    val indexedItems = editableItems.mapIndexed { idx, item -> idx to item }
        .sortedByDescending { (_, item) ->
            (item.selectedAnswer == null || item.reviewReason != ReviewReason.NONE) && !item.manuallyVerified
        }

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
                        else session.resolvedLearnerName ?: "Sheet ${session.sheetCode}",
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
                        text = "$flaggedCount item(s) have blanks, multiple marks, or unclear shading. Please manually validate below.",
                        style = MaterialTheme.typography.labelMedium,
                        color = AccentAmber,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        text = "All ${editableItems.size} items verified cleanly. Confirm to record score.",
                        style = MaterialTheme.typography.labelMedium,
                        color = SchoolGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Wrong test paper warning card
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

        // Missing answer key notice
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
                val isIssue = (item.selectedAnswer == null || item.reviewReason != ReviewReason.NONE) && !item.manuallyVerified
                val choices = if (item.questionType == QuestionType.MCQ) mcqLabels else tfLabels
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isIssue) Color(0xFFFFFBEB) else MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isIssue) AccentAmber else MaterialTheme.colorScheme.outline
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
                            when {
                                item.manuallyVerified -> Text(
                                    text = "Validated (${item.selectedAnswer ?: "Blank"})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SchoolGreen,
                                    fontWeight = FontWeight.Bold
                                )
                                item.reviewReason != ReviewReason.NONE -> Text(
                                    text = "Issue: ${item.reviewReason.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AccentAmber,
                                    fontWeight = FontWeight.Bold
                                )
                                item.selectedAnswer == null -> Text(
                                    text = "Issue: Blank (Tap to validate)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AccentAmber,
                                    fontWeight = FontWeight.Bold
                                )
                                else -> Text(
                                    text = item.selectedAnswer,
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

/**
 * Matches the camera frame to PreviewView's FILL_CENTER visible framing (with a 12% margin)
 * so off-screen desk clutter cannot distract corner detection or skew perspective.
 */
private fun cropToVisibleViewport(bitmap: Bitmap, viewWidth: Int, viewHeight: Int): Bitmap {
    if (viewWidth <= 0 || viewHeight <= 0 || bitmap.width <= 0 || bitmap.height <= 0) return bitmap
    val viewAspect = viewWidth.toFloat() / viewHeight.toFloat()
    val bmpAspect = bitmap.width.toFloat() / bitmap.height.toFloat()
    if (kotlin.math.abs(bmpAspect - viewAspect) < 0.04f) return bitmap

    return if (bmpAspect > viewAspect) {
        val targetAspect = (viewAspect * 1.12f).coerceAtMost(bmpAspect)
        val cropW = (bitmap.height * targetAspect).roundToInt().coerceIn(1, bitmap.width)
        val left = ((bitmap.width - cropW) / 2).coerceAtLeast(0)
        if (cropW >= bitmap.width - 8) bitmap
        else Bitmap.createBitmap(bitmap, left, 0, cropW, bitmap.height)
    } else {
        val targetAspect = (viewAspect / 1.12f).coerceAtLeast(bmpAspect)
        val cropH = (bitmap.width / targetAspect).roundToInt().coerceIn(1, bitmap.height)
        val top = ((bitmap.height - cropH) / 2).coerceAtLeast(0)
        if (cropH >= bitmap.height - 8) bitmap
        else Bitmap.createBitmap(bitmap, 0, top, bitmap.width, cropH)
    }
}
