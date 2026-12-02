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
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Groups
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
    onClassRecords: () -> Unit,
    onSettings: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val stats by viewModel.dashboardStats.collectAsStateWithLifecycle()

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
                    .widthIn(max = 900.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Hero School Header Banner
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(236.dp)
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
                                            NavyPrimary.copy(alpha = 0.86f),
                                            NavyPrimaryDark.copy(alpha = 0.96f)
                                        )
                                    )
                                )
                        )
                        Image(
                            painter = painterResource(id = R.drawable.img_bagacay_crest),
                            contentDescription = null,
                            alpha = 0.10f,
                            modifier = Modifier
                                .size(196.dp)
                                .align(Alignment.CenterEnd)
                                .padding(end = 10.dp),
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
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.White.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "OMR SCANNER & GENERATOR",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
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

                // Balanced 2x2 Workspace Navigation Grid (Class, Examinations, Sheets Scanned, Class Records)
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

                // Innovation & School Seal Footer Card
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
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
                                    .size(46.dp)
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
