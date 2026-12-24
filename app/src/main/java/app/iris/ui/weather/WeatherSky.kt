package app.iris.ui.weather

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.iris.assistant.WeatherKind
import app.iris.ui.motion.IrisMotion

/** Where the light comes from: beside the headline of a card, or for a low one with text up to the end of its line, half behind the corner. */
internal enum class SunPlace(private val fromEnd: Int, private val fromTop: Int) {
    BESIDE_TITLE(38, 30), CORNER(12, -4);

    /** On the right, or where the script runs from right to left on the left: always opposite to where the headline starts. */
    fun on(sky: DrawScope): Offset = with(sky) {
        val end = fromEnd.dp.toPx()
        Offset(if (layoutDirection == LayoutDirection.Rtl) end else size.width - end, fromTop.dp.toPx())
    }
}

/** What a headline leaves free at its end for [SunPlace.BESIDE_TITLE]. */
internal val SunRoom = 56.dp

/**
 * A card's sky with its [content] on it, whose white text reads anywhere and whatever the weather does (V2UiRenderTestWeatherContrast
 * measures it). The sky is a calm gradient, clouds and fog are only a hint on it. What is bright stays bright where there is no text:
 * the sun has its place, a bolt strikes beside the words, and drops and flakes grow quiet behind them, for which every text on the
 * sky says where it is ([onSky]).
 *
 * One running clock drives it, so nothing jumps when a loop ends, and only the canvas is redrawn. Where decoration rests
 * (docs/DESIGN.md, section 8) it is a still picture; without [moving] it is the gradient alone.
 */
@Composable
internal fun WeatherSky(kind: WeatherKind, modifier: Modifier = Modifier, sun: SunPlace = SunPlace.BESIDE_TITLE, moving: Boolean = true, content: @Composable () -> Unit) {
    val texts = remember { SkyTexts() }
    Box(modifier.onPlaced { texts.sky = it }.semantics { this[SkyTexts.Key] = texts }) {
        if (moving) MovingSky(kind, sun, texts, Modifier.matchParentSize())
        else Canvas(Modifier.matchParentSize()) { drawRect(Brush.verticalGradient(skyColors(kind))) }
        CompositionLocalProvider(LocalSkyTexts provides texts, content)
    }
}

@Composable
private fun MovingSky(kind: WeatherKind, sun: SunPlace, texts: SkyTexts, modifier: Modifier) {
    val clock = remember { mutableFloatStateOf(0f) }
    val runs = IrisMotion.level.decorates
    LaunchedEffect(runs) {
        if (!runs) return@LaunchedEffect
        val start = withInfiniteAnimationFrameNanos { it }
        while (true) withInfiniteAnimationFrameNanos { clock.floatValue = (it - start) / 1_000_000_000f }
    }
    Canvas(modifier) { weatherSky(kind, clock.floatValue, sun, texts.all, texts.dotted) }
}

/** The whole picture, [t] seconds after it appeared, with [texts] and [charts] on it. */
internal fun DrawScope.weatherSky(kind: WeatherKind, t: Float, sun: SunPlace, texts: List<Rect>, charts: List<Rect> = emptyList()) {
    val flash = if (kind == WeatherKind.STORM) flash(t) else 0f
    drawRect(Brush.verticalGradient(skyColors(kind)))
    if (kind == WeatherKind.SUN) sun(t, sun.on(this))
    if (flash > 0f) drawRect(Color(0xFFDDE8FF).copy(alpha = 0.20f * flash))
    // Faded as one layer: where clouds cover each other it gets no brighter than one of them is.
    drawContext.canvas.saveLayer(size.toRect(), Paint().apply { alpha = strength(kind) })
    weatherClouds(kind, t, flash)
    drawContext.canvas.restore()
    weatherFalls(kind, t, flash, texts, charts)
}

/** Top, middle and lower edge. Dark enough for white text by themselves. */
private fun skyColors(kind: WeatherKind): List<Color> = when (kind) {
    WeatherKind.SUN -> listOf(Color(0xFF1450B4), Color(0xFF1B61C8), Color(0xFF2269CE))
    WeatherKind.CLOUD -> listOf(Color(0xFF2A3A4E), Color(0xFF36485E), Color(0xFF41546A))
    WeatherKind.RAIN -> listOf(Color(0xFF1F2B3A), Color(0xFF293B4F), Color(0xFF34485D))
    WeatherKind.STORM -> listOf(Color(0xFF11141D), Color(0xFF232A3B), Color(0xFF394257))
    WeatherKind.SNOW -> listOf(Color(0xFF33506E), Color(0xFF3D5C7C), Color(0xFF486889))
    WeatherKind.FOG -> listOf(Color(0xFF3C4550), Color(0xFF47515C), Color(0xFF525C67))
}

/** How strongly clouds and fog show. As much as the text on them allows. */
private fun strength(kind: WeatherKind): Float = when (kind) {
    WeatherKind.SUN, WeatherKind.CLOUD -> .28f
    WeatherKind.RAIN, WeatherKind.STORM -> .37f
    WeatherKind.SNOW -> .20f
    WeatherKind.FOG -> .40f
}
