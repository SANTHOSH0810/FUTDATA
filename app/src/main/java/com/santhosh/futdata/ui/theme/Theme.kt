package com.santhosh.futdata.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val PitchNightColorScheme = darkColorScheme(
    primary = LimeAccent,
    onPrimary = OnLimeAccent,
    primaryContainer = PitchGreenContainerDark,
    onPrimaryContainer = OnPitchGreenContainerDark,
    secondary = GoalGold,
    onSecondary = Color(0xFF3E2E00),
    tertiary = MissGrey,
    background = PitchNightGradientBottom,
    onBackground = Color(0xFFE4F1E8),
    surface = PitchNightSurface,
    onSurface = Color(0xFFE4F1E8),
    surfaceVariant = PitchNightSurfaceVariant,
    onSurfaceVariant = PitchNightOnSurfaceVariant,
)

@Composable
fun FUTDATATheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PitchNightColorScheme,
        typography = Typography,
        content = content
    )
}
