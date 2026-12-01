package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AssignmentTurnedIn
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.example.ui.components.DashboardActionTile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatSummaryCard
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
    onCreateExam: () -> Unit,
    onGenerateSheets: () -> Unit,
    onScanSheets: () -> Unit,
    onAnswerKeys: () -> Unit,
    onLearners: () -> Unit,
    onRecords: () -> Unit,
    onReports: () -> Unit,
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
                    .widthIn(max = 960.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Hero School Header Banner
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(232.dp)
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
                                            NavyPrimary.copy(alpha = 0.95f)
                                        )
                                    )
                                )
                        )
                        // Subtle decorative school logo watermark on right edge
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
                                .padding(horizontal = 20.dp, vertical = 20.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.size(72.dp),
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

                // Live Statistics
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SectionHeader(
                            title = "Overview Statistics",
                            subtitle = "Live records saved on this device"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatSummaryCard(
                                label = "Examinations",
                                value = stats.totalExams.toString(),
                                icon = Icons.Default.Description,
                                accentColor = NavyPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            StatSummaryCard(
                                label = "Learners",
                                value = stats.totalLearners.toString(),
                                icon = Icons.Default.Groups,
                                accentColor = SchoolGreen,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatSummaryCard(
                                label = "Sheets Scanned",
                                value = stats.totalScannedSheets.toString(),
                                icon = Icons.Default.QrCodeScanner,
                                accentColor = AccentAmber,
                                modifier = Modifier.weight(1f)
                            )
                            StatSummaryCard(
                                label = "Completed Exams",
                                value = stats.totalCompletedExams.toString(),
                                icon = Icons.Default.AssignmentTurnedIn,
                                accentColor = SchoolGreen,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 8 Primary Modules
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SectionHeader(
                            title = "Examination Workspace",
                            subtitle = "Select a module to begin"
                        )

                        val tiles = listOf(
                            TileSpec(
                                "Create New Examination",
                                "Configure subject, grade, MCQ & T/F items",
                                Icons.Default.AddCircle,
                                NavyPrimary,
                                "tile_create_exam",
                                onCreateExam
                            ),
                            TileSpec(
                                "Generate Answer Sheets",
                                "Printable A4 PDFs with unique codes & AS_KEY",
                                Icons.Default.Print,
                                SchoolGreen,
                                "tile_generate_sheets",
                                onGenerateSheets
                            ),
                            TileSpec(
                                "Scan Answer Sheets",
                                "Camera OMR individual & batch sheet reader",
                                Icons.Default.CameraAlt,
                                NavyPrimary,
                                "tile_scan_sheets",
                                onScanSheets
                            ),
                            TileSpec(
                                "Answer Key Management",
                                "Encode or scan AS_KEY, revisions & rescoring",
                                Icons.Default.Key,
                                SchoolGreen,
                                "tile_answer_keys",
                                onAnswerKeys
                            ),
                            TileSpec(
                                "Learner Management",
                                "Manage roster, sections & CSV/Excel import",
                                Icons.Default.School,
                                NavyPrimary,
                                "tile_learners",
                                onLearners
                            ),
                            TileSpec(
                                "Examination Records",
                                "Browse by Subject, Grade, Term & Exam Type",
                                Icons.Default.FolderOpen,
                                SchoolGreen,
                                "tile_records",
                                onRecords
                            ),
                            TileSpec(
                                "Generate Score Reports",
                                "Individual & Class PDF/Excel + Item Analysis",
                                Icons.Default.Analytics,
                                NavyPrimary,
                                "tile_reports",
                                onReports
                            ),
                            TileSpec(
                                "Settings and Backup",
                                "School info, sensitivity, backup & restore",
                                Icons.Default.Settings,
                                SchoolGreen,
                                "tile_settings",
                                onSettings
                            )
                        )

                        val columns = if (isWide) 4 else 2
                        tiles.chunked(columns).forEach { rowTiles ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowTiles.forEach { spec ->
                                    DashboardActionTile(
                                        title = spec.title,
                                        subtitle = spec.subtitle,
                                        icon = spec.icon,
                                        accentColor = spec.color,
                                        testTag = spec.tag,
                                        onClick = spec.onClick,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(columns - rowTiles.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // Recent Examination Activities
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SectionHeader(
                            title = "Recent Examination Activities",
                            subtitle = "Automatic audit log of creations, scans, and key updates"
                        )
                        if (recentLogs.isEmpty()) {
                            EmptyStateCard(
                                icon = Icons.Default.History,
                                title = "No Examination Activity Yet",
                                message = "Create your first examination or register learners to begin generating and scanning answer sheets.",
                                actionLabel = "Create First Examination",
                                onAction = onCreateExam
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

private data class TileSpec(
    val title: String,
    val subtitle: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val color: Color,
    val tag: String,
    val onClick: () -> Unit
)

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
