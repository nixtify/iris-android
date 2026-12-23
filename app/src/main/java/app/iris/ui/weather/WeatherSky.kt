package app.iris.ui.weather

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import app.iris.assistant.WeatherKind
import app.iris.ui.motion.IrisMotion

/** Where the light comes from: beside the headline of a card, or for a low one with text up to its right edge, half behind the corner. */
internal enum class SunPlace(val fromRight: Int, val fromTop: Int) { BESIDE_TITLE(38, 30), CORNER(12, -4) }

/** What a headline leaves free on its right for [SunPlace.BESIDE_TITLE]. */
internal val SunRoom = 56.dp

/**
 * The sky behind white text: a calm gradient and on it, faintly, what the weather does, so that text of any size reads anywhere on it
 * (V2UiRenderTestWeatherContrast measures it). Only the sun keeps its brightness; it stands where no text is.
 * One running clock drives it, so nothing jumps when a loop ends, and only the canvas is redrawn. Where decoration rests
 * (docs/DESIGN.md, section 8) it is a still picture; without [moving] it is the gradient alone.
 */
@Composable
internal fun WeatherSky(kind: WeatherKind, modifier: Modifier = Modifier, sun: SunPlace = SunPlace.BESIDE_TITLE, moving: Boolean = true) {
    if (!moving) return Canvas(modifier) { drawRect(Brush.verticalGradient(skyColors(kind))) }
    val clock = remember { mutableFloatStateOf(0f) }
    val runs = IrisMotion.level.decorates
    LaunchedEffect(runs) {
        if (!runs) return@LaunchedEffect
        val start = withInfiniteAnimationFrameNanos { it }
        while (true) withInfiniteAnimationFrameNanos { clock.floatValue = (it - start) / 1_000_000_000f }
    }
    Canvas(modifier) { weatherSky(kind, clock.floatValue, sun) }
}

/** The whole picture, [t] seconds after it appeared. */
internal fun DrawScope.weatherSky(kind: WeatherKind, t: Float, sun: SunPlace) {
    drawRect(Brush.verticalGradient(skyColors(kind)))
    if (kind == WeatherKind.SUN) sun(t, Offset(size.width - sun.fromRight.dp.toPx(), sun.fromTop.dp.toPx()))
    // Faded as one layer: where clouds cover each other it gets no brighter than one of them is.
    drawContext.canvas.saveLayer(size.toRect(), Paint().apply { alpha = strength(kind) })
    weatherThings(kind, t)
    drawContext.canvas.restore()
}

/** Top, middle and lower edge. Dark enough for white text by themselves. */
private fun skyColors(kind: WeatherKind): List<Color> = when (kind) {
    WeatherKind.SUN -> listOf(Color(0xFF1450B4), Color(0xFF1B61C8), Color(0xFF2269CE))
    WeatherKind.CLOUD -> listOf(Color(0xFF2A3A4E), Color(0xFF36485E), Color(0xFF41546A))
    WeatherKind.RAIN -> listOf(Color(0xFF1F2B3A), Color(0xFF293B4F), Color(0xFF34485D))
    WeatherKind.STORM -> listOf(Color(0xFF11141D), Color(0xFF232A3B), Color(0xFF394257))
    WeatherKind.SNOW -> listOf(Color(0xFF1F3146), Color(0xFF2A4058), Color(0xFF354C64))
    WeatherKind.FOG -> listOf(Color(0xFF3C4550), Color(0xFF47515C), Color(0xFF525C67))
}

/** How strongly clouds, rain and snow show. As much as the text on them allows. */
private fun strength(kind: WeatherKind): Float = when (kind) {
    WeatherKind.SUN -> .28f
    WeatherKind.CLOUD -> .28f
    WeatherKind.RAIN -> .37f
    WeatherKind.STORM -> .32f
    WeatherKind.SNOW -> .24f
    WeatherKind.FOG -> .4f
}
