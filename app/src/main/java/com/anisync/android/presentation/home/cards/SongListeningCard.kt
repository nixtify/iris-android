package com.anisync.android.presentation.home.cards

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shown while Iris listens to a song: a soft shape that breathes, turns slowly and ripples outwards. It is not the
 * microphone button's pulse: it is rounder, slower and layered, so listening for a song looks like its own thing.
 */
@Composable
fun SongListeningCard(phase: String? = null, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "songListening")
    val t by transition.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val ripple by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "ripple")
    val c1 = MaterialTheme.colorScheme.primary
    val c2 = MaterialTheme.colorScheme.tertiary
    val c3 = MaterialTheme.colorScheme.secondary
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.extraLarge, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Canvas(Modifier.fillMaxWidth().height(190.dp)) {
                val center = Offset(size.width / 2, size.height / 2)
                val base = size.height * 0.27f * (1f + 0.07f * sin(t * 3f))
                // ripples
                repeat(3) { i ->
                    val p = (ripple + i / 3f) % 1f
                    drawCircle(c1.copy(alpha = (1f - p) * 0.22f), radius = base * (1f + p * 0.9f), center = center, style = Stroke(width = 3.dp.toPx()))
                }
                rotate(degrees = t * 57.3f * 0.35f, pivot = center) {
                    val path = Path()
                    val n = 72
                    for (i in 0..n) {
                        val a = (i.toFloat() / n) * 2f * PI.toFloat()
                        val r = base * (1f + 0.10f * sin(3 * a + 2f * t) + 0.07f * sin(5 * a - 3f * t) + 0.05f * cos(2 * a + t))
                        val x = center.x + r * cos(a); val y = center.y + r * sin(a)
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    path.close()
                    drawPath(path, Brush.sweepGradient(listOf(c1, c2, c3, c1), center))
                }
            }
            if (phase == "RECORDING") {
                // Live wave that follows the loudness of what is being recorded, as in Audile.
                val level by org.stypox.dicio.iris.music.MusicRecognition.level.collectAsState()
                val levelState = androidx.compose.runtime.rememberUpdatedState(level)
                WaveAnimated(
                    activated = level > 0.15f, soundLevelState = levelState,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp).height(56.dp),
                    properties = WaveAnimatedProperties(baseColor = c1.copy(alpha = 0.6f), activatedColor = c1),
                )
            }
            Text(
                stringResource(when (phase) { "FINGERPRINT" -> R.string.song_phase_fingerprint; "NETWORK" -> R.string.song_phase_network; else -> R.string.home_listening_hint }),
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
