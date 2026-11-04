package com.anisync.android.presentation.home.cards

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iris.assistant.ChatCard
import app.iris.assistant.WeatherKind
import com.anisync.android.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The weather as a card: a moving backdrop for the kind of weather (rain falls, snow drifts, sun glows, clouds pass,
 * storms flash, fog rolls) with the numbers on top. The data is what the weather source reported; the animation only
 * illustrates it. The card is always dark-backed so the white text reads in every theme.
 */
@Composable
fun WeatherCard(card: ChatCard.Weather, modifier: Modifier = Modifier) {
    val sky = skyColors(card.kind)
    Box(modifier.fillMaxWidth().height(176.dp).clip(RoundedCornerShape(28.dp)).background(Brush.verticalGradient(sky))) {
        WeatherBackdrop(card.kind, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(card.city, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(card.period + " · " + card.condition, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(card.temperature, color = Color.White, fontWeight = FontWeight.Light, fontSize = 52.sp)
                Column(horizontalAlignment = Alignment.End) {
                    card.range?.let { Text(it, color = Color.White, fontSize = 14.sp) }
                    card.rainChance?.let { Text(stringResource(R.string.weather_rain_chance, it), color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp) }
                }
            }
        }
    }
}

internal fun skyColors(kind: WeatherKind): List<Color> = when (kind) {
    WeatherKind.SUN -> listOf(Color(0xFF2E86DE), Color(0xFF74B9FF))
    WeatherKind.CLOUD -> listOf(Color(0xFF576574), Color(0xFF8395A7))
    WeatherKind.RAIN -> listOf(Color(0xFF2C3E50), Color(0xFF4A6278))
    WeatherKind.STORM -> listOf(Color(0xFF1B1F2B), Color(0xFF3B4256))
    WeatherKind.SNOW -> listOf(Color(0xFF6C86A3), Color(0xFFB0C4DE))
    WeatherKind.FOG -> listOf(Color(0xFF6B7380), Color(0xFF9AA3AE))
}

@Composable
internal fun WeatherBackdrop(kind: WeatherKind, modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "weather")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(if (kind == WeatherKind.SUN) 12000 else 1600, easing = LinearEasing), RepeatMode.Restart), label = "phase")
    val slow by t.animateFloat(0f, 1f, infiniteRepeatable(tween(18000, easing = LinearEasing), RepeatMode.Restart), label = "slow")
    val flash by t.animateFloat(0f, 1f, infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart), label = "flash")
    Canvas(modifier) {
        when (kind) {
            WeatherKind.SUN -> sun(phase)
            WeatherKind.CLOUD -> { clouds(slow, 0.5f) }
            WeatherKind.RAIN -> { clouds(slow, 0.6f); rain(phase, 46) }
            WeatherKind.STORM -> {
                clouds(slow, 0.7f); rain(phase, 60)
                // A short white flash once per cycle.
                val f = if (flash in 0.78f..0.82f || flash in 0.86f..0.88f) 0.35f else 0f
                if (f > 0f) drawRect(Color.White.copy(alpha = f))
            }
            WeatherKind.SNOW -> snow(slow)
            WeatherKind.FOG -> fog(slow)
        }
    }
}

private fun DrawScope.sun(phase: Float) {
    val c = Offset(size.width * 0.82f, size.height * 0.28f)
    drawCircle(Color(0x33FFE58A), radius = 90f + 10f * sin(phase * 2 * PI.toFloat()), center = c)
    drawCircle(Color(0xFFFFE58A), radius = 34f, center = c)
    rotate(phase * 360f, c) {
        repeat(12) { i ->
            val a = i * (2 * PI / 12).toFloat()
            drawLine(Color(0xAAFFE58A), c + Offset(cos(a) * 48f, sin(a) * 48f), c + Offset(cos(a) * 70f, sin(a) * 70f), strokeWidth = 5f)
        }
    }
}

private fun DrawScope.clouds(slow: Float, alpha: Float) {
    fun cloud(x: Float, y: Float, s: Float) {
        val col = Color.White.copy(alpha = alpha * 0.55f)
        drawCircle(col, 26f * s, Offset(x, y)); drawCircle(col, 34f * s, Offset(x + 30f * s, y - 12f * s))
        drawCircle(col, 28f * s, Offset(x + 62f * s, y)); drawCircle(col, 22f * s, Offset(x + 90f * s, y + 4f * s))
    }
    val span = size.width + 240f
    cloud(((slow * span + 0f) % span) - 120f, size.height * 0.22f, 1.2f)
    cloud(((slow * span + span * 0.55f) % span) - 120f, size.height * 0.40f, 0.9f)
}

private fun DrawScope.rain(phase: Float, count: Int) {
    repeat(count) { i ->
        val x = (i * 97 % 1000) / 1000f * size.width
        val y = ((phase + (i * 37 % 100) / 100f) % 1f) * size.height
        drawLine(Color(0xAAB8D8FF), Offset(x, y), Offset(x - 6f, y + 22f), strokeWidth = 3f)
    }
}

private fun DrawScope.snow(slow: Float) {
    repeat(40) { i ->
        val x = ((i * 61 % 1000) / 1000f * size.width) + sin((slow * 2 * PI + i).toFloat()) * 10f
        val y = ((slow * 3f + (i * 29 % 100) / 100f) % 1f) * size.height
        drawCircle(Color.White.copy(alpha = 0.85f), 3f + (i % 3), Offset(x, y))
    }
}

private fun DrawScope.fog(slow: Float) {
    repeat(4) { i ->
        val y = size.height * (0.25f + i * 0.17f)
        val x = ((slow + i * 0.25f) % 1f) * size.width * 1.4f - size.width * 0.2f
        drawRect(Color.White.copy(alpha = 0.18f), Offset(x - size.width * 0.5f, y), androidx.compose.ui.geometry.Size(size.width * 1.0f, 24f))
    }
}
