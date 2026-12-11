package com.syna.voicelab.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object SynaColors {
    val Background = Color(0xFF080D14)
    val Surface = Color(0xFF101925)
    val SurfaceElevated = Color(0xFF142333)
    val Border = Color(0xFF23394A)
    val Cyan = Color(0xFF00DDF5)
    val CyanSoft = Color(0xFF77F1FF)
    val Text = Color(0xFFF2F7FA)
    val Muted = Color(0xFF8FA3B3)
    val Success = Color(0xFF4DE39B)
    val Warning = Color(0xFFFFC56E)
    val Danger = Color(0xFFFF7185)
}

private val SynaDarkScheme = darkColorScheme(
    primary = SynaColors.Cyan,
    onPrimary = Color(0xFF00232A),
    secondary = SynaColors.CyanSoft,
    background = SynaColors.Background,
    onBackground = SynaColors.Text,
    surface = SynaColors.Surface,
    onSurface = SynaColors.Text,
    surfaceVariant = SynaColors.SurfaceElevated,
    onSurfaceVariant = SynaColors.Muted,
    outline = SynaColors.Border,
    error = SynaColors.Danger,
)

@Composable
fun SynaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = SynaDarkScheme, content = content)
}
