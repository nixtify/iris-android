package com.anisync.android.presentation.home.cards

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iris.assistant.ChatCard
import app.iris.assistant.WeatherKind
import app.iris.ui.motion.IrisMotion
import com.anisync.android.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

/**
 * The weather as a card: a moving backdrop for the kind of weather (rain falls in layers, snow drifts, the sun glows,
 * clouds pass at different depths, storms strike, fog rolls) with the numbers on top. The data is what the weather source reported; the animation only
 * illustrates it. The card is always dark-backed so the white text reads in every theme.
 */
@Composable
fun WeatherCard(card: ChatCard.Weather, modifier: Modifier = Modifier) {
    val sky = skyColors(card.kind)
    Box(modifier.fillMaxWidth().height(176.dp).clip(RoundedCornerShape(28.dp)).background(Brush.verticalGradient(sky))) {
        WeatherBackdrop(card.kind, Modifier.fillMaxSize())
        // A light shade towards the bottom keeps the numbers readable on the bright skies.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.22f))))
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
    WeatherKind.SUN -> listOf(Color(0xFF1E6FD9), Color(0xFF4D9BEF), Color(0xFF8CC4FF))
    WeatherKind.CLOUD -> listOf(Color(0xFF4A5B6E), Color(0xFF6C7F93), Color(0xFF93A4B5))
    WeatherKind.RAIN -> listOf(Color(0xFF1F2B3A), Color(0xFF33475C), Color(0xFF4C647B))
    WeatherKind.STORM -> listOf(Color(0xFF11141D), Color(0xFF232A3B), Color(0xFF394257))
    WeatherKind.SNOW -> listOf(Color(0xFF5B7591), Color(0xFF8AA3BD), Color(0xFFBFD0E1))
    WeatherKind.FOG -> listOf(Color(0xFF5E6772), Color(0xFF858E99), Color(0xFFA9B1BA))
}

/**
 * The moving sky. Everything is measured in dp and driven by one running clock (seconds since it appeared), so
 * nothing jumps when a loop ends and the picture looks the same on every screen density. Only the canvas is redrawn.
 * Where decoration rests (docs/DESIGN.md, section 8) it is a still picture.
 */
@Composable
internal fun WeatherBackdrop(kind: WeatherKind, modifier: Modifier) {
    val clock = remember { mutableFloatStateOf(0f) }
    val moving = IrisMotion.level.decorates
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        val start = withInfiniteAnimationFrameNanos { it }
        while (true) withInfiniteAnimationFrameNanos { clock.floatValue = (it - start) / 1_000_000_000f }
    }
    Canvas(modifier) {
        val t = clock.floatValue
        when (kind) {
            WeatherKind.SUN -> { sun(t, 1f); clouds(t, HighClouds, Color.White, Color(0xFFEAF3FF)) }
            WeatherKind.CLOUD -> { sun(t, 0.30f, disc = false); clouds(t, FairClouds, Color.White, Color(0xFFD5DFEA)) }
            WeatherKind.RAIN -> { rain(t, 1f, 0.22f); clouds(t, RainClouds, Color(0xFF93A2B3), Color(0xFF5B6B7F)) }
            WeatherKind.STORM -> { val flash = lightning(t); rain(t, 1.3f, 0.36f); clouds(t, RainClouds, Color(0xFF6B7789).lighten(flash), Color(0xFF3C4759).lighten(flash * 0.6f)) }
            WeatherKind.SNOW -> { clouds(t, SnowClouds, Color.White, Color(0xFFDCE6F0)); snow(t) }
            WeatherKind.FOG -> fog(t)
        }
    }
}

/** A steady pseudo-random number in 0..1 for item [i]: the same every frame, different per [salt]. */
private fun rnd(i: Int, salt: Int): Float {
    val v = sin(i * 12.9898f + salt * 78.233f) * 43758.547f
    return v - floor(v)
}

private fun Color.lighten(by: Float): Color = Color(red + (1f - red) * by, green + (1f - green) * by, blue + (1f - blue) * by, alpha)

/** The sun in the upper right: a breathing halo, soft rays that turn slowly, a warm disc and two faint reflections. */
private fun DrawScope.sun(t: Float, strength: Float, disc: Boolean = true) {
    val u = 1.dp.toPx()
    val c = Offset(size.width - 56 * u, 50 * u)
    val halo = 130 * u * (1f + 0.05f * sin(t * 0.8f))
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE9A3).copy(alpha = 0.50f * strength), Color(0xFFFFE9A3).copy(alpha = 0.14f * strength), Color.Transparent), c, halo), halo, c)
    // Overcast: only the brightness behind the clouds, no disc and no rays.
    if (!disc) return
    val rays = 10
    repeat(rays) { i ->
        val angle = (t * 0.07f) + i * (2 * PI.toFloat() / rays)
        val reach = (82 + 14 * sin(t * 1.1f + i * 2.1f)) * u
        val half = 0.12f
        val path = Path().apply {
            moveTo(c.x + cos(angle - half) * 32 * u, c.y + sin(angle - half) * 32 * u)
            lineTo(c.x + cos(angle) * reach, c.y + sin(angle) * reach)
            lineTo(c.x + cos(angle + half) * 32 * u, c.y + sin(angle + half) * 32 * u)
            close()
        }
        drawPath(path, Color(0xFFFFF2C2).copy(alpha = 0.15f * strength))
    }
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFFBEA), Color(0xFFFFDA6B)), c, 27 * u), 27 * u, c, alpha = strength.coerceIn(0f, 1f))
    if (strength > 0.9f) {
        // Reflections on the line from the sun towards the lower left.
        val dx = -0.83f; val dy = 0.55f
        drawCircle(Color.White.copy(alpha = 0.10f), 9 * u, Offset(c.x + dx * 96 * u, c.y + dy * 96 * u))
        drawCircle(Color.White.copy(alpha = 0.07f), 17 * u, Offset(c.x + dx * 160 * u, c.y + dy * 160 * u))
    }
}

/** One cloud of a layer: where it floats (share of the height), how big, how fast (dp per second), how solid, and where it starts. */
private class Drift(val y: Float, val scale: Float, val speed: Float, val alpha: Float, val start: Float)

private val HighClouds = listOf(Drift(0.60f, 0.70f, 4f, 0.30f, 0.15f), Drift(0.30f, 0.50f, 2.5f, 0.22f, 0.65f))
private val FairClouds = listOf(Drift(0.22f, 0.75f, 4f, 0.40f, 0.10f), Drift(0.50f, 0.65f, 5f, 0.34f, 0.62f), Drift(0.34f, 1.25f, 8f, 0.86f, 0.38f), Drift(0.62f, 1.00f, 10f, 0.74f, 0.88f))
// A ceiling of cloud along the top edge: mostly the undersides show, so the place name above stays readable.
private val RainClouds = listOf(Drift(0.05f, 1.05f, 3f, 0.50f, 0.02f), Drift(0.02f, 1.25f, 5f, 0.62f, 0.36f), Drift(0.06f, 1.10f, 4f, 0.56f, 0.70f), Drift(0.03f, 0.95f, 6f, 0.48f, 0.90f))
private val SnowClouds = listOf(Drift(0.04f, 1.10f, 3f, 0.34f, 0.12f), Drift(0.02f, 1.25f, 4f, 0.40f, 0.52f), Drift(0.05f, 1.00f, 5f, 0.32f, 0.86f))

/** Clouds drifting to the right in layers; the far ones are smaller, paler and slower. Each leaves on one side and returns on the other. */
private fun DrawScope.clouds(t: Float, layer: List<Drift>, top: Color, bottom: Color) {
    val u = 1.dp.toPx()
    layer.forEach { d ->
        val reach = 80 * u * d.scale
        val span = size.width + 2 * reach
        val x = ((d.start * span + t * d.speed * u) % span) - reach
        cloud(x, size.height * d.y, d.scale * u, top.copy(alpha = d.alpha), bottom.copy(alpha = d.alpha * 0.9f))
    }
}

/** A cloud around ([cx], [cy]): a flat-bottomed bank with three domes, lit from above. [s] is the size of one unit in pixels. */
private fun DrawScope.cloud(cx: Float, cy: Float, s: Float, top: Color, bottom: Color) {
    val path = Path().apply {
        addRoundRect(RoundRect(cx - 62 * s, cy - 6 * s, cx + 62 * s, cy + 20 * s, CornerRadius(13 * s)))
        addOval(Rect(Offset(cx - 30 * s, cy - 8 * s), 22 * s))
        addOval(Rect(Offset(cx + 2 * s, cy - 20 * s), 30 * s))
        addOval(Rect(Offset(cx + 36 * s, cy - 6 * s), 21 * s))
    }
    drawPath(path, Brush.verticalGradient(listOf(top, bottom), cy - 50 * s, cy + 20 * s))
}

/** Rain in three depths: far drops are short, thin and slow, near ones long, bright and fast, with a small ring where they land. */
private fun DrawScope.rain(t: Float, force: Float, slant: Float) {
    val u = 1.dp.toPx()
    val w = size.width; val h = size.height
    // count, length, speed (dp per second), brightness, width
    val layers = arrayOf(floatArrayOf(26f, 10f, 250f, 0.24f, 1.0f), floatArrayOf(22f, 16f, 370f, 0.42f, 1.4f), floatArrayOf(14f, 23f, 500f, 0.66f, 1.8f))
    layers.forEachIndexed { depth, l ->
        val count = (l[0] * force).toInt(); val length = l[1] * u; val speed = l[2] * u * force
        val travel = h + length
        repeat(count) { i ->
            val progress = ((t * speed / travel) + rnd(i, depth + 1)) % 1f
            val y = progress * travel - length
            val x = rnd(i, depth + 11) * (w + 40 * u) - slant * y
            drawLine(Color(0xFFCFE4FF).copy(alpha = l[3]), Offset(x, y), Offset(x - slant * length, y + length), strokeWidth = l[4] * u, cap = StrokeCap.Round)
            if (depth == 2 && progress > 0.9f) {
                val p = (progress - 0.9f) / 0.1f
                drawOval(Color(0xFFCFE4FF).copy(alpha = 0.35f * (1f - p)), Offset(x - slant * length - 7 * u * p, h - 5 * u - 2 * u * p), Size(14 * u * p, 4 * u * p), style = Stroke(1 * u))
            }
        }
    }
}

/**
 * Lightning: every few seconds, at an irregular moment, a jagged bolt drops from the clouds and the sky lights up
 * twice in quick succession, fading out instead of switching off. Returns how bright the flash is right now (0..1).
 */
private fun DrawScope.lightning(t: Float): Float {
    val u = 1.dp.toPx()
    val period = 5.5f
    val strike = floor(t / period).toInt()
    val since = t - strike * period - (1f + rnd(strike, 3) * 2.5f)
    fun pulse(d: Float) = if (d < 0f) 0f else exp(-d * 13f)
    val flash = max(pulse(since), 0.65f * pulse(since - 0.17f))
    if (flash < 0.02f) return 0f
    drawRect(Color(0xFFDDE8FF).copy(alpha = 0.26f * flash))
    val path = Path()
    var x = size.width * (0.22f + 0.5f * rnd(strike, 7)); var y = size.height * 0.20f
    path.moveTo(x, y)
    val steps = 6
    repeat(steps) { j ->
        x += (rnd(strike * 31 + j, 5) - 0.5f) * 34 * u
        y += (size.height * 0.62f) / steps
        path.lineTo(x, y)
    }
    drawPath(path, Color(0xFFBFD4FF).copy(alpha = 0.45f * flash), style = Stroke(7 * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, Color.White.copy(alpha = flash.coerceAtMost(1f)), style = Stroke(2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    return flash
}

/** Snow in three depths, each flake swaying on its own; a pale glow gathers along the ground. */
private fun DrawScope.snow(t: Float) {
    val u = 1.dp.toPx()
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.20f)), h - 34 * u, h), Offset(0f, h - 34 * u), Size(w, 34 * u))
    // count, radius, fall (dp per second), sway, brightness
    val layers = arrayOf(floatArrayOf(20f, 1.3f, 16f, 5f, 0.50f), floatArrayOf(16f, 2.1f, 26f, 8f, 0.75f), floatArrayOf(10f, 3.1f, 38f, 11f, 0.95f))
    layers.forEachIndexed { depth, l ->
        val travel = h + 12 * u
        repeat(l[0].toInt()) { i ->
            val y = ((t * l[2] * u / travel) + rnd(i, depth + 21)) % 1f * travel - 6 * u
            val x = rnd(i, depth + 31) * w + sin(t * (0.6f + 0.5f * rnd(i, 41)) + i * 1.3f) * l[3] * u
            drawCircle(Color.White.copy(alpha = l[4]), l[1] * u, Offset(x, y))
        }
    }
}

/** Fog: wide, soft-edged veils sliding past each other in both directions, slowly rising and sinking. */
private fun DrawScope.fog(t: Float) {
    val u = 1.dp.toPx()
    val w = size.width; val h = size.height
    repeat(5) { i ->
        val width = w * (1.1f + 0.3f * rnd(i, 51))
        val height = (26 + 12 * (i % 2)) * u
        val y = h * (0.14f + i * 0.18f) + sin(t * 0.25f + i * 1.9f) * 5 * u
        val speed = (6 + 3 * i) * u * (if (i % 2 == 0) 1f else -1f)
        val span = w + width
        val shift = ((rnd(i, 61) * span + t * speed) % span + span) % span
        val x = shift - width
        val veil = Color.White.copy(alpha = 0.16f + 0.05f * (i % 3))
        drawRoundRect(Brush.horizontalGradient(listOf(Color.Transparent, veil, veil, Color.Transparent), x, x + width), Offset(x, y), Size(width, height), CornerRadius(height / 2))
    }
}
