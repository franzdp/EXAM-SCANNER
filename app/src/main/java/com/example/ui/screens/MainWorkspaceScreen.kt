package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.SchoolGreen
import com.example.ui.viewmodel.ClassSubTab
import com.example.ui.viewmodel.ExamSubTab
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.RecordsSubTab
import com.example.ui.viewmodel.SettingsSubTab
import com.example.ui.viewmodel.WorkspaceTab
import java.io.File

@Composable
fun MainWorkspaceScreen(
    viewModel: MainViewModel,
    onGoCreateExam: () -> Unit,
    onGoEditExam: (Long) -> Unit,
    onGoAnswerKey: (Long) -> Unit,
    onGoScanner: (Long) -> Unit,
    onGoScanKey: (Long) -> Unit,
    onGoReports: (Long) -> Unit,
    onOpenResult: (Long) -> Unit
) {
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val classSubTab by viewModel.classSubTab.collectAsStateWithLifecycle()
    val examSubTab by viewModel.examSubTab.collectAsStateWithLifecycle()
    val recordsSubTab by viewModel.recordsSubTab.collectAsStateWithLifecycle()
    val settingsSubTab by viewModel.settingsSubTab.collectAsStateWithLifecycle()
    val selectedExamId by viewModel.selectedExamId.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val exams by viewModel.exams.collectAsStateWithLifecycle()
    val stats by viewModel.dashboardStats.collectAsStateWithLifecycle()
    val isSidebarVisible by viewModel.isSidebarVisible.collectAsStateWithLifecycle()

    val activeExam = exams.firstOrNull { it.id == selectedExamId }

    BackHandler(enabled = activeTab != WorkspaceTab.HOME || activeExam != null) {
        if (activeTab == WorkspaceTab.EXAMS && activeExam != null) {
            viewModel.selectExam(null)
        } else {
            viewModel.selectTab(WorkspaceTab.HOME)
        }
    }

    val activeSubTitle = when (activeTab) {
        WorkspaceTab.HOME -> "Overview"
        WorkspaceTab.CLASS -> "Class • ${classSubTab.title}"
        WorkspaceTab.EXAMS -> if (activeExam != null) {
            "${activeExam.subjectName} • ${examSubTab.title}"
        } else {
            "Examinations"
        }
        WorkspaceTab.RECORDS -> "Class Records • ${recordsSubTab.title}"
        WorkspaceTab.SETTINGS -> "Settings • ${settingsSubTab.title}"
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(
                color = NavyPrimary,
                contentColor = Color.White,
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = { viewModel.toggleSidebar() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("toggle_sidebar_button")
                    ) {
                        Icon(
                            imageVector = if (isSidebarVisible) Icons.AutoMirrored.Filled.MenuOpen else Icons.Default.Menu,
                            contentDescription = if (isSidebarVisible) "Hide menu" else "Show menu",
                            tint = Color.White
                        )
                    }

                    Surface(
                        modifier = Modifier.size(36.dp),
                        shape = CircleShape,
                        color = Color.White
                    ) {
                        if (settings.schoolLogoPath.isNotBlank() && File(settings.schoolLogoPath).exists()) {
                            AsyncImage(
                                model = Uri.fromFile(File(settings.schoolLogoPath)),
                                contentDescription = "School logo",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(2.dp)
                                    .clip(CircleShape),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.img_bagacay_crest),
                                contentDescription = "Bagacay Elementary School crest",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(2.dp)
                                    .clip(CircleShape),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = settings.schoolName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeSubTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9DE6C0),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onGoCreateExam,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("topbar_create_exam_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "New Examination",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isWideScreen = maxWidth >= 600.dp
            val sidebarWidth = if (isWideScreen) 196.dp else 118.dp

            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    // Collapsible Left Side Navigation Column: All Tabs & Sub-Tabs Listed Clearly
                    AnimatedVisibility(
                        visible = isSidebarVisible,
                        enter = expandHorizontally() + fadeIn(),
                        exit = shrinkHorizontally() + fadeOut()
                    ) {
                        Row(modifier = Modifier.fillMaxHeight()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .width(sidebarWidth)
                                    .fillMaxHeight()
                            ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(top = 8.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "MENU",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )

                            // 0. Overview
                            SidebarMainTabItem(
                                label = "Overview",
                                icon = Icons.Default.Home,
                                selected = activeTab == WorkspaceTab.HOME,
                                accentColor = NavyPrimary,
                                testTag = "sidebar_tab_home",
                                onClick = { viewModel.selectTab(WorkspaceTab.HOME) }
                            )

                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            )

                            // 1. Class + Sub-Tabs
                            SidebarMainTabItem(
                                label = "Class",
                                badge = "${stats.totalLearners}",
                                icon = Icons.Default.Groups,
                                selected = activeTab == WorkspaceTab.CLASS,
                                accentColor = SchoolGreen,
                                testTag = "sidebar_tab_class",
                                onClick = { viewModel.selectTab(WorkspaceTab.CLASS) }
                            )
                            ClassSubTab.entries.forEach { sub ->
                                SidebarSubTabItem(
                                    label = sub.title,
                                    selected = activeTab == WorkspaceTab.CLASS && classSubTab == sub,
                                    accentColor = SchoolGreen,
                                    testTag = "sidebar_sub_class_${sub.name.lowercase()}",
                                    onClick = { viewModel.selectClassSubTab(sub) }
                                )
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            )

                            // 2. Examinations + Sub-Tabs
                            SidebarMainTabItem(
                                label = "Exams",
                                badge = "${stats.totalExams}",
                                icon = Icons.Default.Description,
                                selected = activeTab == WorkspaceTab.EXAMS,
                                accentColor = NavyPrimary,
                                testTag = "sidebar_tab_exams",
                                onClick = { viewModel.selectTab(WorkspaceTab.EXAMS) }
                            )
                            if (activeExam != null) {
                                SidebarSubTabItem(
                                    label = "All Exams",
                                    leadingIcon = Icons.AutoMirrored.Filled.ArrowBack,
                                    selected = false,
                                    accentColor = NavyPrimary,
                                    testTag = "sidebar_sub_exams_back",
                                    onClick = { viewModel.selectExam(null) }
                                )
                                ExamSubTab.entries.forEach { sub ->
                                    SidebarSubTabItem(
                                        label = sub.title,
                                        selected = activeTab == WorkspaceTab.EXAMS && examSubTab == sub,
                                        accentColor = NavyPrimary,
                                        testTag = "sidebar_sub_exam_${sub.name.lowercase()}",
                                        onClick = { viewModel.selectExamSubTab(sub) }
                                    )
                                }
                            } else {
                                SidebarSubTabItem(
                                    label = "Exam List",
                                    selected = activeTab == WorkspaceTab.EXAMS,
                                    accentColor = NavyPrimary,
                                    testTag = "sidebar_sub_exam_list",
                                    onClick = { viewModel.selectExam(null) }
                                )
                                SidebarSubTabItem(
                                    label = "+ New Exam",
                                    selected = false,
                                    accentColor = SchoolGreen,
                                    testTag = "sidebar_sub_exam_create",
                                    onClick = onGoCreateExam
                                )
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            )

                            // 3. Scan Sheets (Triggers Full-Screen Scanner)
                            SidebarMainTabItem(
                                label = "Scan Sheet",
                                badge = "${stats.totalScannedSheets}",
                                icon = Icons.Default.QrCodeScanner,
                                selected = false,
                                accentColor = AccentAmber,
                                testTag = "sidebar_tab_scan",
                                onClick = { onGoScanner(activeExam?.id ?: -1L) }
                            )

                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            )

                            // 4. Class Records + Sub-Tabs
                            SidebarMainTabItem(
                                label = "Records",
                                badge = "${stats.totalClassRecords}",
                                icon = Icons.Default.MenuBook,
                                selected = activeTab == WorkspaceTab.RECORDS,
                                accentColor = NavyPrimary,
                                testTag = "sidebar_tab_records",
                                onClick = { viewModel.selectTab(WorkspaceTab.RECORDS) }
                            )
                            RecordsSubTab.entries.forEach { sub ->
                                SidebarSubTabItem(
                                    label = sub.title,
                                    selected = activeTab == WorkspaceTab.RECORDS && recordsSubTab == sub,
                                    accentColor = NavyPrimary,
                                    testTag = "sidebar_sub_records_${sub.name.lowercase()}",
                                    onClick = { viewModel.selectRecordsSubTab(sub) }
                                )
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            )

                            // 5. Settings + Sub-Tabs
                            SidebarMainTabItem(
                                label = "Settings",
                                icon = Icons.Default.Settings,
                                selected = activeTab == WorkspaceTab.SETTINGS,
                                accentColor = NavyPrimary,
                                testTag = "sidebar_tab_settings",
                                onClick = { viewModel.selectTab(WorkspaceTab.SETTINGS) }
                            )
                            SettingsSubTab.entries.forEach { sub ->
                                SidebarSubTabItem(
                                    label = sub.title,
                                    selected = activeTab == WorkspaceTab.SETTINGS && settingsSubTab == sub,
                                    accentColor = NavyPrimary,
                                    testTag = "sidebar_sub_settings_${sub.name.lowercase()}",
                                    onClick = { viewModel.selectSettingsSubTab(sub) }
                                )
                            }
                        }
                    }

                    VerticalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                    )
                        }
                    }

                    // Center-to-Right Data Display Area
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        val showSubTabStrip = !isSidebarVisible &&
                            activeTab != WorkspaceTab.HOME &&
                            (activeTab != WorkspaceTab.EXAMS || activeExam != null)
                        if (showSubTabStrip) {
                            HiddenSidebarSubTabStrip(
                                activeTab = activeTab,
                                classSubTab = classSubTab,
                                examSubTab = examSubTab,
                                recordsSubTab = recordsSubTab,
                                settingsSubTab = settingsSubTab,
                                hasActiveExam = activeExam != null,
                                onSelectClassSub = { viewModel.selectClassSubTab(it) },
                                onBackExams = { viewModel.selectExam(null) },
                                onSelectExamSub = { viewModel.selectExamSubTab(it) },
                                onSelectRecordsSub = { viewModel.selectRecordsSubTab(it) },
                                onSelectSettingsSub = { viewModel.selectSettingsSubTab(it) }
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            when (activeTab) {
                                WorkspaceTab.HOME -> {
                                    DashboardOverviewPane(
                                        viewModel = viewModel,
                                        showSquareTabs = !isSidebarVisible,
                                        onExaminations = { viewModel.selectTab(WorkspaceTab.EXAMS) },
                                        onLearners = { viewModel.selectTab(WorkspaceTab.CLASS) },
                                        onScanSheets = { onGoScanner(-1L) },
                                        onClassRecords = { viewModel.selectTab(WorkspaceTab.RECORDS) }
                                    )
                                }
                                WorkspaceTab.CLASS -> {
                                    LearnerManagementPane(
                                        viewModel = viewModel,
                                        activeSubTab = classSubTab,
                                        onSelectSubTab = { viewModel.selectClassSubTab(it) }
                                    )
                                }
                                WorkspaceTab.EXAMS -> {
                                    ExamManagementPane(
                                        viewModel = viewModel,
                                        selectedExamId = selectedExamId,
                                        activeSubTab = examSubTab,
                                        onSelectExam = { viewModel.selectExam(it) },
                                        onSelectSubTab = { viewModel.selectExamSubTab(it) },
                                        onGoCreateExam = onGoCreateExam,
                                        onGoEditExam = onGoEditExam,
                                        onGoAnswerKey = onGoAnswerKey,
                                        onGoScanner = onGoScanner,
                                        onGoScanKey = onGoScanKey,
                                        onGoReports = onGoReports,
                                        onOpenResult = onOpenResult
                                    )
                                }
                                WorkspaceTab.RECORDS -> {
                                    ClassRecordsPane(
                                        viewModel = viewModel,
                                        activeSubTab = recordsSubTab,
                                        onSelectSubTab = { viewModel.selectRecordsSubTab(it) },
                                        onOpenResult = onOpenResult,
                                        onOpenLearners = { viewModel.selectTab(WorkspaceTab.CLASS) },
                                        onOpenExaminations = { viewModel.selectTab(WorkspaceTab.EXAMS) }
                                    )
                                }
                                WorkspaceTab.SETTINGS -> {
                                    SettingsBackupPane(
                                        viewModel = viewModel,
                                        activeSubTab = settingsSubTab
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Phone-Style Shortcut Dock (sits cleanly below content so nothing is covered)
                Surface(
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                    shadowElevation = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PhoneDockShortcutItem(
                            label = "Menu",
                            icon = Icons.Default.Home,
                            accentColor = NavyPrimary,
                            selected = activeTab == WorkspaceTab.HOME,
                            testTag = "dock_shortcut_menu",
                            onClick = { viewModel.selectTab(WorkspaceTab.HOME) },
                            modifier = Modifier.weight(1f)
                        )
                        PhoneDockShortcutItem(
                            label = "Class",
                            icon = Icons.Default.Groups,
                            accentColor = SchoolGreen,
                            selected = activeTab == WorkspaceTab.CLASS,
                            testTag = "dock_shortcut_class",
                            onClick = { viewModel.selectTab(WorkspaceTab.CLASS) },
                            modifier = Modifier.weight(1f)
                        )
                        PhoneDockShortcutItem(
                            label = "Exams",
                            icon = Icons.Default.Description,
                            accentColor = NavyPrimary,
                            selected = activeTab == WorkspaceTab.EXAMS,
                            testTag = "dock_shortcut_exams",
                            onClick = { viewModel.selectTab(WorkspaceTab.EXAMS) },
                            modifier = Modifier.weight(1f)
                        )
                        PhoneDockShortcutItem(
                            label = "Scan",
                            icon = Icons.Default.QrCodeScanner,
                            accentColor = AccentAmber,
                            selected = false,
                            testTag = "dock_shortcut_scan",
                            onClick = { onGoScanner(activeExam?.id ?: -1L) },
                            modifier = Modifier.weight(1f)
                        )
                        PhoneDockShortcutItem(
                            label = "Records",
                            icon = Icons.Default.MenuBook,
                            accentColor = NavyPrimary,
                            selected = activeTab == WorkspaceTab.RECORDS,
                            testTag = "dock_shortcut_records",
                            onClick = { viewModel.selectTab(WorkspaceTab.RECORDS) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HiddenSidebarSubTabStrip(
    activeTab: WorkspaceTab,
    classSubTab: ClassSubTab,
    examSubTab: ExamSubTab,
    recordsSubTab: RecordsSubTab,
    settingsSubTab: SettingsSubTab,
    hasActiveExam: Boolean,
    onSelectClassSub: (ClassSubTab) -> Unit,
    onBackExams: () -> Unit,
    onSelectExamSub: (ExamSubTab) -> Unit,
    onSelectRecordsSub: (RecordsSubTab) -> Unit,
    onSelectSettingsSub: (SettingsSubTab) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (activeTab) {
                    WorkspaceTab.CLASS -> {
                        items(ClassSubTab.entries) { sub ->
                            FilterChip(
                                selected = classSubTab == sub,
                                onClick = { onSelectClassSub(sub) },
                                label = { Text(sub.title) }
                            )
                        }
                    }
                    WorkspaceTab.EXAMS -> {
                        if (hasActiveExam) {
                            item {
                                FilterChip(
                                    selected = false,
                                    onClick = onBackExams,
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "All Exams",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text("All Exams") }
                                )
                            }
                            items(ExamSubTab.entries) { sub ->
                                FilterChip(
                                    selected = examSubTab == sub,
                                    onClick = { onSelectExamSub(sub) },
                                    label = { Text(sub.title) }
                                )
                            }
                        }
                    }
                    WorkspaceTab.RECORDS -> {
                        items(RecordsSubTab.entries) { sub ->
                            FilterChip(
                                selected = recordsSubTab == sub,
                                onClick = { onSelectRecordsSub(sub) },
                                label = { Text(sub.title) }
                            )
                        }
                    }
                    WorkspaceTab.SETTINGS -> {
                        items(SettingsSubTab.entries) { sub ->
                            FilterChip(
                                selected = settingsSubTab == sub,
                                onClick = { onSelectSettingsSub(sub) },
                                label = { Text(sub.title) }
                            )
                        }
                    }
                    WorkspaceTab.HOME -> Unit
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        }
    }
}

@Composable
private fun SidebarMainTabItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accentColor: Color,
    testTag: String,
    badge: String? = null,
    onClick: () -> Unit
) {
    val bgColor = if (selected) accentColor.copy(alpha = 0.13f) else Color.Transparent
    val fgColor = if (selected) accentColor else MaterialTheme.colorScheme.onSurface

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(20.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accentColor)
            )
        }
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fgColor,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!badge.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (selected) accentColor.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.Bold,
                    color = fgColor,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun SidebarSubTabItem(
    label: String,
    selected: Boolean,
    accentColor: Color,
    testTag: String,
    leadingIcon: ImageVector? = null,
    onClick: () -> Unit
) {
    val bgColor = if (selected) accentColor.copy(alpha = 0.10f) else Color.Transparent
    val textColor = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 40.dp)
            .padding(start = 16.dp, end = 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(13.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(if (selected) accentColor else MaterialTheme.colorScheme.outline)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PhoneDockShortcutItem(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(vertical = 3.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // Phone launcher style rounded square icon tile matching square-tab icons
        Surface(
            modifier = Modifier.size(36.dp),
            shape = RoundedCornerShape(11.dp),
            color = if (selected) accentColor else accentColor.copy(alpha = 0.14f),
            shadowElevation = if (selected) 3.dp else 0.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) Color.White else accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
