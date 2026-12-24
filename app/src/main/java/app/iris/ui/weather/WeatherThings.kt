package app.iris.ui.weather

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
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
 * The clouds of a [kind] of weather, or its fog, [t] seconds after it appeared; [flash] lights up those of a storm. Everything here is
 * measured in dp, so the picture looks the same on every screen density.
 */
internal fun DrawScope.weatherClouds(kind: WeatherKind, t: Float, flash: Float) = when (kind) {
    WeatherKind.SUN -> clouds(t, HighClouds, Color.White, Color(0xFFEAF3FF))
    WeatherKind.CLOUD -> clouds(t, FairClouds, Color.White, Color(0xFFD5DFEA))
    WeatherKind.RAIN -> clouds(t, RainClouds, Color(0xFF93A2B3), Color(0xFF5B6B7F))
    WeatherKind.STORM -> clouds(t, RainClouds, Color(0xFF6B7789).lighten(flash), Color(0xFF3C4759).lighten(flash * 0.6f))
    WeatherKind.SNOW -> clouds(t, SnowClouds, Color.White, Color(0xFFDCE6F0))
    WeatherKind.FOG -> fog(t)
}

/** What comes down from them. Behind [texts] only as much of it is left as they can bear, and no flake passes for a value in [charts]. */
internal fun DrawScope.weatherFalls(kind: WeatherKind, t: Float, flash: Float, texts: List<Rect>, charts: List<Rect>) {
    fun quiet(behind: Float, around: List<Rect> = texts) = Quiet(around, behind, 18.dp.toPx())
    when (kind) {
        WeatherKind.RAIN -> rain(t, 1f, 0.22f, quiet(0.27f))
        WeatherKind.STORM -> { rain(t, 1.3f, 0.36f, quiet(0.17f)); bolt(t, flash, quiet(0.03f)) }
        WeatherKind.SNOW -> snow(t, quiet(0.05f, texts + charts))
        else -> Unit
    }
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
private fun DrawScope.rain(t: Float, force: Float, slant: Float, quiet: Quiet) {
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
            val alpha = l[3] * quiet.at(x - slant * length, y, x, y + length)
            drawLine(Color(0xFFCFE4FF).copy(alpha = alpha), Offset(x, y), Offset(x - slant * length, y + length), strokeWidth = l[4] * u, cap = StrokeCap.Round)
            if (depth == 2 && progress > 0.9f) {
                val p = (progress - 0.9f) / 0.1f
                val at = Offset(x - slant * length - 7 * u * p, h - 5 * u - 2 * u * p); val ring = Size(14 * u * p, 4 * u * p)
                drawOval(Color(0xFFCFE4FF).copy(alpha = 0.35f * (1f - p) * quiet.at(at.x, at.y, at.x + ring.width, at.y + ring.height)), at, ring, style = Stroke(1 * u))
            }
        }
    }
}

private const val StormPeriod = 5.5f

/** How bright a storm is lit up right now (0..1): every few seconds, at an irregular moment, twice in quick succession and fading out instead of switching off. */
internal fun flash(t: Float): Float {
    val strike = floor(t / StormPeriod).toInt()
    val since = t - strike * StormPeriod - (1f + rnd(strike, 3) * 2.5f)
    fun pulse(d: Float) = if (d < 0f) 0f else exp(-d * 13f)
    return max(pulse(since), 0.65f * pulse(since - 0.17f)).takeIf { it >= 0.02f }?.coerceAtMost(1f) ?: 0f
}

/** The jagged bolt that belongs to a [flash]. It drops where the texts leave the most room. */
private fun DrawScope.bolt(t: Float, flash: Float, quiet: Quiet) {
    if (flash == 0f) return
    val u = 1.dp.toPx()
    val strike = floor(t / StormPeriod).toInt()
    val (start, room) = quiet.gap(size.width, rnd(strike, 7))
    val stray = (room - 4 * u).coerceIn(6 * u, 34 * u)
    val steps = 7
    val corners = List(steps + 1) { j ->
        Offset(start + if (j == 0) 0f else (rnd(strike * 31 + j, 5) - 0.5f) * 2 * stray * (0.5f + 0.5f * j / steps), size.height * (0.08f + 0.80f * j / steps))
    }
    // A glow and the bolt in it, in short pieces that are each as strong as their own place allows. One layer each, so that no joint shows.
    listOf(Triple(9f, Color(0xFFBFD4FF), 0.40f), Triple(2.4f, Color.White, 1f)).forEach { (width, color, strength) ->
        drawContext.canvas.saveLayer(size.toRect(), Paint().apply { alpha = strength * flash })
        corners.zipWithNext { a, b ->
            repeat(5) { i ->
                val from = lerp(a, b, i / 5f); val to = lerp(a, b, (i + 1) / 5f); val half = width * u / 2
                val near = quiet.at(minOf(from.x, to.x) - half, from.y - half, maxOf(from.x, to.x) + half, to.y + half)
                drawLine(color.copy(alpha = near), from, to, width * u, StrokeCap.Round)
            }
        }
        drawContext.canvas.restore()
    }
}

/** Snow in three depths, each flake swaying on its own; a pale glow gathers along the ground. */
private fun DrawScope.snow(t: Float, quiet: Quiet) {
    val u = 1.dp.toPx()
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.35f)), h - 14 * u, h), Offset(0f, h - 14 * u), Size(w, 14 * u))
    // count, radius, fall (dp per second), sway, brightness
    val layers = arrayOf(floatArrayOf(34f, 1.3f, 16f, 5f, 0.55f), floatArrayOf(26f, 2.1f, 26f, 8f, 0.80f), floatArrayOf(15f, 3.1f, 38f, 11f, 0.95f))
    layers.forEachIndexed { depth, l ->
        val travel = h + 12 * u
        repeat(l[0].toInt()) { i ->
            val y = ((t * l[2] * u / travel) + rnd(i, depth + 21)) % 1f * travel - 6 * u
            val x = rnd(i, depth + 31) * w + sin(t * (0.6f + 0.5f * rnd(i, 41)) + i * 1.3f) * l[3] * u
            val r = l[1] * u
            drawCircle(Color.White.copy(alpha = l[4] * quiet.at(x - r, y - r, x + r, y + r)), r, Offset(x, y))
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
