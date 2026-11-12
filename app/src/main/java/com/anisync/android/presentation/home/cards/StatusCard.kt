package com.anisync.android.presentation.home.cards

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import com.anisync.android.presentation.util.LocalAppSettings
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.iris.assistant.ChatCard
import app.iris.assistant.StatusKind

/** One clean card for the small answers: flashlight, battery, time, alarm, timer, calculation. */
@Composable
fun StatusCard(card: ChatCard.Status, modifier: Modifier = Modifier) {
    val on = card.kind == StatusKind.FLASHLIGHT_ON
    val motion by LocalAppSettings.current.bouncyAnimations.collectAsState()
    val glow by if (on && motion) rememberInfiniteTransition(label = "glow").animateFloat(0.55f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "g") else remember { mutableFloatStateOf(1f) }
    val container = if (on) Color(0xFF4A3F00) else MaterialTheme.colorScheme.surfaceContainerHigh
    val accent = if (on) Color(0xFFFFD54F) else MaterialTheme.colorScheme.primary
    Surface(color = container, shape = MaterialTheme.shapes.extraLarge, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(if (card.kind == StatusKind.BATTERY) 72.dp else 44.dp), contentAlignment = Alignment.Center) {
                if (on) Canvas(Modifier.size(76.dp)) { drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.55f * glow), Color.Transparent))) }
                if (card.kind == StatusKind.BATTERY && card.value != null) {
                    val track = MaterialTheme.colorScheme.outlineVariant
                    Canvas(Modifier.size(72.dp)) {
                        val stroke = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                        val inset = 4.dp.toPx()
                        drawArc(track, -90f, 360f, false, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), style = stroke)
                        drawArc(accent, -90f, 360f * card.value, false, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), style = stroke)
                    }
                }
                Icon(iconFor(card.kind), null, Modifier.size(26.dp), tint = accent)
            }
            Column(Modifier.weight(1f)) {
                Text(card.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 28.sp), color = if (on) Color.White else MaterialTheme.colorScheme.onSurface)
                card.detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, color = if (on) Color.White.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

private fun iconFor(kind: StatusKind) = when (kind) {
    StatusKind.FLASHLIGHT_ON -> Icons.Outlined.FlashlightOn
    StatusKind.FLASHLIGHT_OFF -> Icons.Outlined.FlashlightOff
    StatusKind.BATTERY -> Icons.Outlined.BatteryChargingFull
    StatusKind.TIME -> Icons.Outlined.Schedule
    StatusKind.ALARM -> Icons.Outlined.Alarm
    StatusKind.TIMER -> Icons.Outlined.Timer
    StatusKind.CALCULATION -> Icons.Outlined.Calculate
}
