package com.neurasamu.build.neura_dub.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkStudioColorScheme = darkColorScheme(
    primary = StudioCyan,
    onPrimary = StudioBg,
    secondary = StudioAmber,
    onSecondary = StudioBg,
    tertiary = StudioGreen,
    background = StudioBg,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = StudioBorder,
    error = StudioRose
)

@Composable
fun SaMuDubTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkStudioColorScheme,
        typography = SaMuDubTypography,
        content = content
    )
}
