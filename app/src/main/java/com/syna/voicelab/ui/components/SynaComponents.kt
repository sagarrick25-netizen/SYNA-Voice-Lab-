package com.syna.voicelab.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.syna.voicelab.ui.theme.SynaColors

val LocalSynaHapticsEnabled = staticCompositionLocalOf { true }

@Composable
fun SynaCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth().border(1.dp, SynaColors.Border, RoundedCornerShape(22.dp)),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = SynaColors.Surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) { Column(Modifier.padding(18.dp), content = content) }
}

@Composable
fun SectionTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = SynaColors.Text)
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = SynaColors.Muted)
        }
    }
}

@Composable
fun PrimaryAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val haptics = LocalHapticFeedback.current
    val hapticsEnabled = LocalSynaHapticsEnabled.current
    Button(
        onClick = { if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress); onClick() },
        enabled = enabled,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = SynaColors.Cyan, contentColor = ColorOnCyan, disabledContainerColor = SynaColors.SurfaceElevated, disabledContentColor = SynaColors.Muted),
    ) { Text(text, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp) }
}

private val ColorOnCyan = androidx.compose.ui.graphics.Color(0xFF00232A)

@Composable
fun SecondaryAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val haptics = LocalHapticFeedback.current
    val hapticsEnabled = LocalSynaHapticsEnabled.current
    OutlinedButton(
        onClick = { if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress); onClick() },
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(15.dp),
        border = BorderStroke(1.dp, SynaColors.Border),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = SynaColors.Text, disabledContentColor = SynaColors.Muted),
    ) { Text(text, fontWeight = FontWeight.Medium) }
}

@Composable
fun StatusPill(text: String, good: Boolean = false) {
    val color = if (good) SynaColors.Success else SynaColors.Warning
    Surface(shape = CircleShape, color = color.copy(alpha = 0.12f), border = BorderStroke(1.dp, color.copy(alpha = 0.35f))) {
        Row(Modifier.padding(horizontal = 11.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(7.dp))
            Text(text, color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun VoiceOrb(modifier: Modifier = Modifier, active: Boolean = false) {
    val accent = SynaColors.Cyan
    Canvas(modifier.size(204.dp)) {
        val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.32f
        drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0.08f), androidx.compose.ui.graphics.Color.Transparent), center, radius * 2.3f), radius * 2.3f, center)
        repeat(4) { index ->
            drawCircle(accent.copy(alpha = 0.12f + index * 0.025f), radius + index * 8.dp.toPx(), center, style = Stroke(width = if (index == 0) 2.dp.toPx() else 1.dp.toPx()))
        }
        drawCircle(Brush.radialGradient(listOf(ColorOrbCore, ColorOrbEdge), center, radius), radius * 0.86f, center)
        drawCircle(accent.copy(alpha = if (active) 0.95f else 0.65f), radius * 0.86f, center, style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round))
        repeat(24) { index ->
            val angle = index * (Math.PI * 2 / 24)
            val inner = radius * 1.12f
            val outer = inner + (if (index % 3 == 0) 12f else 6f).dp.toPx()
            val start = androidx.compose.ui.geometry.Offset(center.x + kotlin.math.cos(angle).toFloat() * inner, center.y + kotlin.math.sin(angle).toFloat() * inner)
            val end = androidx.compose.ui.geometry.Offset(center.x + kotlin.math.cos(angle).toFloat() * outer, center.y + kotlin.math.sin(angle).toFloat() * outer)
            drawLine(accent.copy(alpha = if (active) 0.75f else 0.35f), start, end, strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

private val ColorOrbCore = androidx.compose.ui.graphics.Color(0xFF0B3242)
private val ColorOrbEdge = androidx.compose.ui.graphics.Color(0xFF07131E)

@Composable
fun RealWaveform(samples: FloatArray, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(48.dp)) {
        if (samples.isEmpty()) return@Canvas
        val bars = 56
        val step = (samples.size / bars).coerceAtLeast(1)
        val barWidth = size.width / (bars * 1.65f)
        val gap = barWidth * 0.65f
        repeat(bars) { index ->
            val start = index * step
            val end = (start + step).coerceAtMost(samples.size)
            var peak = 0f
            for (i in start until end) peak = maxOf(peak, kotlin.math.abs(samples[i]))
            val height = (peak * size.height * 0.92f).coerceAtLeast(3.dp.toPx())
            val x = index * (barWidth + gap)
            drawLine(SynaColors.Cyan.copy(alpha = 0.45f + peak.coerceAtMost(1f) * 0.5f), androidx.compose.ui.geometry.Offset(x, (size.height - height) / 2f), androidx.compose.ui.geometry.Offset(x, (size.height + height) / 2f), barWidth, StrokeCap.Round)
        }
    }
}
