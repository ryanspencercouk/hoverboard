package com.ihvbd.controller.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Night = Color(0xFF070B10)
val Panel = Color(0xFF121820)
val PanelHigh = Color(0xFF1A2330)
val Cyan = Color(0xFF4DE2FF)
val Mint = Color(0xFF7CFFB2)
val Amber = Color(0xFFFFC857)
val Rose = Color(0xFFFF6B7A)
val Ink = Color(0xFFE8EEF6)
val Mute = Color(0xFF93A0B5)

private val DarkColors = darkColorScheme(
    primary = Cyan,
    onPrimary = Color(0xFF00343D),
    secondary = Mint,
    onSecondary = Color(0xFF003822),
    tertiary = Amber,
    background = Night,
    onBackground = Ink,
    surface = Panel,
    onSurface = Ink,
    surfaceVariant = PanelHigh,
    onSurfaceVariant = Mute,
    error = Rose,
    onError = Color(0xFF3B0008),
    outline = Color(0xFF2A3648),
)

@Composable
fun IhvbdTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        content = content,
    )
}
