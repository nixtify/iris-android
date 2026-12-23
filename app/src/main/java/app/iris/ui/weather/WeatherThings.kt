package app.iris.ui.weather

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.iris.assistant.WeatherKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

/**
 * The clouds and what falls from them in a [kind] of weather, [t] seconds after it appeared. Everything is measured in dp, so the
 * picture looks the same on every screen density.
 */
internal fun DrawScope.weatherThings(kind: WeatherKind, t: Float) = when (kind) {
    WeatherKind.SUN -> clouds(t, HighClouds, Color.White, Color(0xFFEAF3FF))
    WeatherKind.CLOUD -> clouds(t, FairClouds, Color.White, Color(0xFFD5DFEA))
    WeatherKind.RAIN -> { rain(t, 1f, 0.22f); clouds(t, RainClouds, Color(0xFF93A2B3), Color(0xFF5B6B7F)) }
    WeatherKind.STORM -> { val flash = lightning(t); rain(t, 1.3f, 0.36f); clouds(t, RainClouds, Color(0xFF6B7789).lighten(flash), Color(0xFF3C4759).lighten(flash * 0.6f)) }
    WeatherKind.SNOW -> { clouds(t, SnowClouds, Color.White, Color(0xFFDCE6F0)); snow(t) }
    WeatherKind.FOG -> fog(t)
}

/** A steady pseudo-random number in 0..1 for item [i]: the same every frame, different per [salt]. */
private fun rnd(i: Int, salt: Int): Float {
    val v = sin(i * 12.9898f + salt * 78.233f) * 43758.547f
    return v - floor(v)
}

private fun Color.lighten(by: Float): Color = Color(red + (1f - red) * by, green + (1f - green) * by, blue + (1f - blue) * by, alpha)

/** The sun at [c]: a warm disc, a breathing halo and soft rays that turn slowly. What reaches the text around it is only a breath. */
internal fun DrawScope.sun(t: Float, c: Offset) {
    val u = 1.dp.toPx()
    val halo = 96 * u * (1f + 0.05f * sin(t * 0.8f))
    drawCircle(Brush.radialGradient(0.28f to Color(0x8CFFE9A3), 0.35f to Color(0x12FFE9A3), 0.55f to Color(0x08FFE9A3), 1f to Color(0x00FFE9A3), center = c, radius = halo), halo, c)
    val rays = 10
    repeat(rays) { i ->
        val angle = (t * 0.07f) + i * (2 * PI.toFloat() / rays)
        val reach = (58 + 8 * sin(t * 1.1f + i * 2.1f)) * u
        val half = 0.12f
        val path = Path().apply {
            moveTo(c.x + cos(angle - half) * 26 * u, c.y + sin(angle - half) * 26 * u)
            lineTo(c.x + cos(angle) * reach, c.y + sin(angle) * reach)
            lineTo(c.x + cos(angle + half) * 26 * u, c.y + sin(angle + half) * 26 * u)
            close()
        }
        drawPath(path, Brush.radialGradient(0.4f to Color(0x59FFF2C2), 0.5f to Color(0x10FFF2C2), 1f to Color(0x00FFF2C2), center = c, radius = reach))
    }
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFFBEA), Color(0xFFFFDA6B)), c, 27 * u), 27 * u, c)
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
