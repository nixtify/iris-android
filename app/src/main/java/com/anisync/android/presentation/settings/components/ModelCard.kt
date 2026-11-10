package com.anisync.android.presentation.settings.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisync.android.presentation.settings.speech.Meter

/** One labelled meter (SPEED or QUALITY): [fill] of [segments] lit, with its [caption] underneath. */
data class ModelMeter(val label: String, val fill: Int, val segments: Int, val caption: String)

/** What a model card shows. Strings are already in the user's language. */
data class ModelCardInfo(
    val name: String,
    val summary: String,
    val facts: String,
    val speed: ModelMeter?,
    val quality: ModelMeter?,
    val recommended: Boolean,
    val inUse: Boolean,
    val installed: Boolean,
    /** 0..1 while downloading; null when not downloading. */
    val progress: Float?,
    val busy: Boolean,
    val error: String?,
)

/**
 * The one model card for speech recognition and voice output: text on the left, SPEED and QUALITY meters on
 * the right at the same height, actions as icons (download, pause, use, trash). The recommended model has a slow
 * sheen across it, the model in use is outlined.
 */
@Composable
fun ModelCard(
    info: ModelCardInfo,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    onUse: (() -> Unit)?,
    downloadDescription: String,
    cancelDescription: String,
    removeDescription: String,
    useDescription: String,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "sheen")
    val sheen by transition.animateFloat(
        initialValue = -0.4f, targetValue = 1.4f,
        animationSpec = infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Restart), label = "sheen",
    )
    val glow = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    Surface(
        color = if (info.inUse) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.extraLarge,
        border = if (info.inUse) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier.fillMaxWidth().then(
            if (info.recommended) Modifier.drawWithContent {
                drawContent()
                val x = size.width * sheen
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, glow, Color.Transparent),
                        start = Offset(x - size.width * 0.25f, 0f), end = Offset(x + size.width * 0.25f, size.height * 0.6f),
                    ),
                )
            } else Modifier,
        ),
    ) {
        Column(Modifier.padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(info.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (info.recommended) Icon(Icons.Filled.Star, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    if (info.summary.isNotBlank()) {
                        Text(info.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    Text(info.facts, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Column(Modifier.width(104.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    info.speed?.let { MeterBlock(it) }
                    info.quality?.let { MeterBlock(it) }
                }
            }
            info.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
            info.progress?.let {
                LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, end = 10.dp))
            }
            if (info.busy && info.progress == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp, end = 10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                when {
                    info.busy || info.progress != null ->
                        IconButton(onClick = onCancel) { Icon(Icons.Outlined.Close, cancelDescription) }
                    info.installed -> {
                        if (onUse != null) {
                            IconButton(onClick = onUse) {
                                if (info.inUse) Icon(Icons.Filled.CheckCircle, useDescription, tint = MaterialTheme.colorScheme.primary)
                                else Icon(Icons.Outlined.RadioButtonUnchecked, useDescription)
                            }
                        }
                        IconButton(onClick = onRemove) { Icon(Icons.Outlined.Delete, removeDescription) }
                    }
                    else -> IconButton(onClick = onDownload) { Icon(Icons.Outlined.CloudDownload, downloadDescription, tint = MaterialTheme.colorScheme.primary) }
                }
            }
        }
    }
}

@Composable
private fun MeterBlock(m: ModelMeter) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(m.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Meter(fill = m.fill, segments = m.segments)
        Text(m.caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
