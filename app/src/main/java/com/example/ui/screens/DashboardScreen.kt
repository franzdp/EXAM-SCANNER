package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.GradeLevel
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.NavyPrimaryDark
import com.example.ui.theme.SchoolGreen
import com.example.ui.viewmodel.MainViewModel
import java.io.File
import java.util.Locale

@Composable
fun DashboardScreen(
    viewModel: MainViewModel,
    onExaminations: () -> Unit,
    onLearners: () -> Unit,
    onScanSheets: () -> Unit,
    onClassRecords: () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            DashboardOverviewPane(
                viewModel = viewModel,
                showSquareTabs = true,
                onExaminations = onExaminations,
                onLearners = onLearners,
                onScanSheets = onScanSheets,
                onClassRecords = onClassRecords
            )
        }
    }
}

@Composable
fun DashboardOverviewPane(
    viewModel: MainViewModel,
    showSquareTabs: Boolean,
    onExaminations: () -> Unit,
    onLearners: () -> Unit,
    onScanSheets: () -> Unit,
    onClassRecords: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val stats by viewModel.dashboardStats.collectAsStateWithLifecycle()
    val answerKeys by viewModel.answerKeys.collectAsStateWithLifecycle()

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isWide = maxWidth >= 560.dp
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 900.dp),
            contentPadding = PaddingValues(bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Extended Professional Hero School Header Banner (no duplicate Settings icon)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isWide) 16.dp else 12.dp, vertical = 12.dp)
                        .clip(RoundedCornerShape(20.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_school_hero_banner),
                        contentDescription = "School examination desk banner",
                        modifier = Modifier.matchParentSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        NavyPrimary.copy(alpha = 0.90f),
                                        NavyPrimaryDark.copy(alpha = 0.97f)
                                    )
                                )
                            )
                    )
                    Image(
                        painter = painterResource(id = R.drawable.img_bagacay_crest),
                        contentDescription = null,
                        alpha = 0.11f,
                        modifier = Modifier
                            .size(210.dp)
                            .align(Alignment.CenterEnd)
                            .padding(end = 12.dp),
                        contentScale = ContentScale.Fit
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f))
                            ) {
                                Text(
                                    text = "OMR SCANNER & GENERATOR",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = SchoolGreen
                            ) {
                                Text(
                                    text = "OFFLINE READY",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Surface(
                                modifier = Modifier.size(76.dp),
                                shape = CircleShape,
                                color = Color.White,
                                border = BorderStroke(2.dp, Color(0xFF9DE6C0))
                            ) {
                                if (settings.schoolLogoPath.isNotBlank() && File(settings.schoolLogoPath).exists()) {
                                    AsyncImage(
                                        model = Uri.fromFile(File(settings.schoolLogoPath)),
                                        contentDescription = "School logo",
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(3.dp)
                                            .clip(CircleShape),
                                        contentScale = ContentScale.Fit
                                    )
                                } else {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_bagacay_crest),
                                        contentDescription = "Bagacay Elementary School Logo",
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(2.dp)
                                            .clip(CircleShape),
                                        contentScale = ContentScale.Fit
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = settings.schoolName.uppercase(Locale.US),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "EXAM READER & ANSWER SHEET GENERATOR",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF9DE6C0)
                                )
                                if (settings.schoolDistrict.isNotBlank()) {
                                    Text(
                                        text = "${settings.schoolDistrict} • Est. 1997",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                                if (settings.schoolHead.isNotBlank()) {
                                    Text(
                                        text = "School Head: ${settings.schoolHead}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Glassmorphic live telemetry bar embedded inside the extended header
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.11f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                HeaderStatColumn("Learners", stats.totalLearners.toString(), Modifier.weight(1f))
                                HeaderStatColumn("Exams", stats.totalExams.toString(), Modifier.weight(1f))
                                HeaderStatColumn("Scanned", stats.totalScannedSheets.toString(), Modifier.weight(1f))
                                HeaderStatColumn("Sections", stats.totalClassRecords.toString(), Modifier.weight(1f))
                            }
                        }

                        // Extended school details strip (when Overview has sidebar open)
                        if (!showSquareTabs) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.Black.copy(alpha = 0.18f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.School,
                                                contentDescription = null,
                                                tint = Color(0xFF9DE6C0),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Default Teacher: ${settings.defaultTeacherName.ifBlank { "Not assigned" }}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = "Keys Ready: ${answerKeys.size}/${stats.totalExams}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF9DE6C0)
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Tune,
                                                contentDescription = null,
                                                tint = Color.White.copy(alpha = 0.85f),
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = "Grade ${GradeLevel.fromCode(settings.defaultGradeLevelCode).code} • ${settings.scanSensitivity.displayName} • Pass ${settings.passingThresholdPercent.toInt()}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.85f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SchoolGreen,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("innovation_credit_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(id = R.string.innovation_credit),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            // Squared Tabs: Hidden on Overview when side menu is visible; shown once side menu is hidden
            if (showSquareTabs) {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SectionHeader(
                            title = "Workspace",
                            subtitle = "1. Set up Class • 2. Manage Examinations • 3. Scan Sheets • 4. View Class Records"
                        )

                        val rowSpacing = Arrangement.spacedBy(12.dp)
                        if (isWide) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = rowSpacing) {
                                FrontpageModuleCard(
                                    stepBadge = "STEP 1",
                                    title = "Class",
                                    subtitle = "Grade levels, sections & #001 learners",
                                    count = stats.totalLearners.toString(),
                                    icon = Icons.Default.Groups,
                                    accentColor = SchoolGreen,
                                    onClick = onLearners,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("card_class")
                                )
                                FrontpageModuleCard(
                                    stepBadge = "STEP 2",
                                    title = "Examinations",
                                    subtitle = "Create exams, keys, sheets & analysis",
                                    count = stats.totalExams.toString(),
                                    icon = Icons.Default.Description,
                                    accentColor = NavyPrimary,
                                    onClick = onExaminations,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("card_examinations")
                                )
                                FrontpageModuleCard(
                                    stepBadge = "STEP 3",
                                    title = "Sheets Scanned",
                                    subtitle = "Open OMR camera scanner",
                                    count = stats.totalScannedSheets.toString(),
                                    icon = Icons.Default.QrCodeScanner,
                                    accentColor = AccentAmber,
                                    onClick = onScanSheets,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("card_sheets_scanned")
                                )
                                FrontpageModuleCard(
                                    stepBadge = "STEP 4",
                                    title = "Class Records",
                                    subtitle = "Section & subject gradebooks",
                                    count = stats.totalClassRecords.toString(),
                                    icon = Icons.Default.MenuBook,
                                    accentColor = NavyPrimary,
                                    onClick = onClassRecords,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("card_class_records")
                                )
                            }
                        } else {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = rowSpacing) {
                                FrontpageModuleCard(
                                    stepBadge = "STEP 1",
                                    title = "Class",
                                    subtitle = "Grades, sections & #001",
                                    count = stats.totalLearners.toString(),
                                    icon = Icons.Default.Groups,
                                    accentColor = SchoolGreen,
                                    onClick = onLearners,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("card_class")
                                )
                                FrontpageModuleCard(
                                    stepBadge = "STEP 2",
                                    title = "Examinations",
                                    subtitle = "Exams, keys & sheets",
                                    count = stats.totalExams.toString(),
                                    icon = Icons.Default.Description,
                                    accentColor = NavyPrimary,
                                    onClick = onExaminations,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("card_examinations")
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = rowSpacing) {
                                FrontpageModuleCard(
                                    stepBadge = "STEP 3",
                                    title = "Sheets Scanned",
                                    subtitle = "Open OMR scanner",
                                    count = stats.totalScannedSheets.toString(),
                                    icon = Icons.Default.QrCodeScanner,
                                    accentColor = AccentAmber,
                                    onClick = onScanSheets,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("card_sheets_scanned")
                                )
                                FrontpageModuleCard(
                                    stepBadge = "STEP 4",
                                    title = "Class Records",
                                    subtitle = "Scores by subject",
                                    count = stats.totalClassRecords.toString(),
                                    icon = Icons.Default.MenuBook,
                                    accentColor = NavyPrimary,
                                    onClick = onClassRecords,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("card_class_records")
                                )
                            }
                        }
                    }
                }
            }

            // Official School Seal Footer Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isWide) 16.dp else 12.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.75f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_bagacay_crest),
                                contentDescription = "Bagacay Elementary School Official Seal",
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape),
                                contentScale = ContentScale.Fit
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(id = R.string.innovation_credit),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = NavyPrimary
                                )
                                Text(
                                    text = "Bagacay Elementary School • District of Culasi",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "100% On-Device OMR • QR-Verified Scoring",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = SchoolGreen
                            )
                            Text(
                                text = "${settings.customSubjects.size} Subjects",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderStatColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.80f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FrontpageModuleCard(
    stepBadge: String,
    title: String,
    subtitle: String,
    count: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.75f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.13f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = stepBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor
                    )
                    Text(
                        text = count,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
