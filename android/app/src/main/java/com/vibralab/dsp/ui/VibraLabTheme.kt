package com.vibralab.dsp.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object StudioColors {
    val Bg = Color(0xFF0B0D11)
    val Panel = Color(0xFF12161D)
    val SurfaceRaised = Color(0xFF181D26)
    val Border = Color(0xFF262D38)
    val Ink = Color(0xFFE6E9EF)
    val Muted = Color(0xFF8B95A7)
    val Amber = Color(0xFFF59E0B)
    val AmberDim = Color(0xFF3A2B12)
    val Cyan = Color(0xFF38BDF8)
    val Violet = Color(0xFFA78BFA)
    val Emerald = Color(0xFF34D399)
    val Danger = Color(0xFFF87171)
}

private val VibraLabDarkScheme = darkColorScheme(
    primary = StudioColors.Amber,
    onPrimary = Color(0xFF111318),
    secondary = StudioColors.Cyan,
    onSecondary = Color(0xFF0B0D11),
    tertiary = StudioColors.Violet,
    background = StudioColors.Bg,
    onBackground = StudioColors.Ink,
    surface = StudioColors.Panel,
    onSurface = StudioColors.Ink,
    surfaceVariant = StudioColors.SurfaceRaised,
    onSurfaceVariant = StudioColors.Muted,
    outline = StudioColors.Border,
    error = StudioColors.Danger
)

@Composable
fun VibraLabTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VibraLabDarkScheme,
        content = content
    )
}
