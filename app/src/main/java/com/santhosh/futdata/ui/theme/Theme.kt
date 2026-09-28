package com.santhosh.futdata.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = PitchGreenDarkPrimary,
    onPrimary = Color(0xFF00390A),
    primaryContainer = PitchGreenContainerDark,
    onPrimaryContainer = OnPitchGreenContainerDark,
    secondary = GoalGold,
    onSecondary = Color(0xFF3E2E00),
    tertiary = MissGrey,
    background = BackgroundDark,
    surface = SurfaceDark,
)

private val LightColorScheme = lightColorScheme(
    primary = PitchGreen,
    onPrimary = Color.White,
    primaryContainer = PitchGreenContainerLight,
    onPrimaryContainer = OnPitchGreenContainerLight,
    secondary = GoalGold,
    onSecondary = Color.White,
    tertiary = MissGrey,
    background = BackgroundLight,
    surface = SurfaceLight,
)

@Composable
fun FUTDATATheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
