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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AssignmentTurnedIn
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.data.local.AuditLogEntity
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.SchoolGreen
import com.example.ui.viewmodel.MainViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    viewModel: MainViewModel,
    onExaminations: () -> Unit,
    onLearners: () -> Unit,
    onScanSheets: () -> Unit,
    onClassRecords: () -> Unit,
    onSettings: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val stats by viewModel.dashboardStats.collectAsStateWithLifecycle()
    val recentLogs by viewModel.recentLogs.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            val isWide = maxWidth >= 700.dp
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 920.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Hero School Header Banner
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(228.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_school_hero_banner),
                            contentDescription = "School examination desk banner",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            NavyPrimary.copy(alpha = 0.88f),
                                            NavyPrimary.copy(alpha = 0.96f)
                                        )
                                    )
                                )
                        )
                        Image(
                            painter = painterResource(id = R.drawable.img_bagacay_crest),
                            contentDescription = null,
                            alpha = 0.10f,
                            modifier = Modifier
                                .size(190.dp)
                                .align(Alignment.CenterEnd)
                                .padding(end = 8.dp),
                            contentScale = ContentScale.Fit
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                IconButton(
                                    onClick = onSettings,
                                    modifier = Modifier.testTag("settings_icon_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = "Settings and Backup",
                                        tint = Color.White
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.size(70.dp),
                                    shape = CircleShape,
                                    color = Color.White,
                                    border = BorderStroke(2.dp, Color.White)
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = settings.schoolName.uppercase(Locale.US),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "EXAM READER AND GENERATOR",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color(0xFF9DE6C0)
                                    )
                                    if (settings.schoolDistrict.isNotBlank()) {
                                        Text(
                                            text = "${settings.schoolDistrict} • Since 1997",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.82f)
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SchoolGreen,
                                modifier = Modifier.testTag("innovation_credit_banner")
                            ) {
                                Text(
                                    text = stringResource(id = R.string.innovation_credit),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                // Frontpage Core Cards (Examinations, Class, Sheets Scanned, Completed Exam, Class Records)
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val rowSpacing = Arrangement.spacedBy(10.dp)
                        if (isWide) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = rowSpacing) {
                                FrontpageModuleCard(
                                    title = "Examinations",
                                    subtitle = "Create, update, request & scan",
                                    count = stats.totalExams.toString(),
                                    icon = Icons.Default.Description,
                                    accentColor = NavyPrimary,
                                    onClick = onExaminations,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("card_examinations")
                                )
                                FrontpageModuleCard(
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
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = rowSpacing) {
                                FrontpageModuleCard(
                                    title = "Completed Exam",
                                    subtitle = "Examinations with scanned scores",
                                    count = stats.totalCompletedExams.toString(),
                                    icon = Icons.Default.AssignmentTurnedIn,
                                    accentColor = SchoolGreen,
                                    onClick = onExaminations,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("card_completed_exam")
                                )
                                FrontpageModuleCard(
                                    title = "Class Records",
                                    subtitle = "Auto-updating section gradebooks",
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
                                    title = "Examinations",
                                    subtitle = "Update, request & scan",
                                    count = stats.totalExams.toString(),
                                    icon = Icons.Default.Description,
                                    accentColor = NavyPrimary,
                                    onClick = onExaminations,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("card_examinations")
                                )
                                FrontpageModuleCard(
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
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = rowSpacing) {
                                FrontpageModuleCard(
                                    title = "Sheets Scanned",
                                    subtitle = "Tap to scan sheets",
                                    count = stats.totalScannedSheets.toString(),
                                    icon = Icons.Default.QrCodeScanner,
                                    accentColor = AccentAmber,
                                    onClick = onScanSheets,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("card_sheets_scanned")
                                )
                                FrontpageModuleCard(
                                    title = "Completed Exam",
                                    subtitle = "Checked examinations",
                                    count = stats.totalCompletedExams.toString(),
                                    icon = Icons.Default.AssignmentTurnedIn,
                                    accentColor = SchoolGreen,
                                    onClick = onExaminations,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("card_completed_exam")
                                )
                            }
                            FrontpageModuleCard(
                                title = "Class Records",
                                subtitle = "Auto-updating class gradebooks per Grade Level & Section",
                                count = stats.totalClassRecords.toString(),
                                icon = Icons.Default.MenuBook,
                                accentColor = NavyPrimary,
                                onClick = onClassRecords,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("card_class_records")
                            )
                        }
                    }
                }

                // Recent Activities
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SectionHeader(
                            title = "Recent Activities",
                            subtitle = "Automatically updates from examinations, scans & answer keys"
                        )
                        if (recentLogs.isEmpty()) {
                            EmptyStateCard(
                                icon = Icons.Default.History,
                                title = "No Recent Activity Yet",
                                message = "Tap Examinations to create an exam, or tap Class to register grade levels, sections, and learners.",
                                actionLabel = "Open Examinations",
                                onAction = onExaminations
                            )
                        }
                    }
                }

                items(recentLogs.take(8), key = { it.id }) { log ->
                    ActivityLogRow(
                        log = log,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                // Innovation & School Seal Footer Card
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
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
                    }
                }
            }
        }
    }
}

@Composable
private fun FrontpageModuleCard(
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = count,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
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

@Composable
private fun ActivityLogRow(
    log: AuditLogEntity,
    modifier: Modifier = Modifier
) {
    val timeText = SimpleDateFormat("MMM dd, hh:mm a", Locale.US).format(Date(log.timestampMillis))
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = log.summary,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (log.details.isNotBlank()) {
                    Text(
                        text = log.details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
