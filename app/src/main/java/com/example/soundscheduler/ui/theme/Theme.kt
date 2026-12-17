package com.example.soundscheduler.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF0B0F1A)
val SurfaceDark = Color(0xFF141B2D)
val SurfaceVariantDark = Color(0xFF1E293B)
val IndigoPrimary = Color(0xFF6366F1)
val TealSecondary = Color(0xFF14B8A6)
val CoralError = Color(0xFFF43F5E)
val AmberWarning = Color(0xFFF59E0B)
val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)

private val AppDarkColorScheme = darkColorScheme(
    primary = IndigoPrimary,
    onPrimary = Color.White,
    secondary = TealSecondary,
    onSecondary = Color(0xFF042F2E),
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = TextSecondary,
    error = CoralError,
    onError = Color.White
)

@Composable
fun SoundSchedulerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppDarkColorScheme,
        content = content
    )
}
