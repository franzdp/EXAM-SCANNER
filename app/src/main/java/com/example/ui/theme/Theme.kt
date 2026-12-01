package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = Color.White,
    primaryContainer = NavyContainer,
    onPrimaryContainer = OnNavyContainer,
    secondary = SchoolGreen,
    onSecondary = Color.White,
    secondaryContainer = SchoolGreenLight,
    onSecondaryContainer = OnSchoolGreenContainer,
    tertiary = AccentAmber,
    onTertiary = Color.White,
    tertiaryContainer = AccentAmberContainer,
    onTertiaryContainer = OnAccentAmberContainer,
    error = ErrorCrimson,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = BackgroundCrisp,
    onBackground = TextInk,
    surface = SurfaceWhite,
    onSurface = TextInk,
    surfaceVariant = SurfaceVariantSlate,
    onSurfaceVariant = TextMuted,
    outline = OutlineSubtle,
    outlineVariant = OutlineStrong
)

private val DarkColorScheme = darkColorScheme(
    primary = NavyPrimaryNight,
    onPrimary = NavyPrimaryDark,
    primaryContainer = NavyPrimary,
    onPrimaryContainer = NavyContainer,
    secondary = SchoolGreenNight,
    onSecondary = OnSchoolGreenContainer,
    secondaryContainer = OnSchoolGreenContainer,
    onSecondaryContainer = SchoolGreenLight,
    background = BackgroundNight,
    onBackground = Color(0xFFF1F5F9),
    surface = SurfaceNight,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF212D3D),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF334155)
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun BagacayExamTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
