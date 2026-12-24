package app.iris.ui.weather

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.SemanticsPropertyKey
import kotlin.math.hypot

/** Where the texts on a sky are, in its own coordinates, so that what falls from it can keep quiet behind them. */
internal class SkyTexts {
    var sky: LayoutCoordinates? = null
    private val texts = mutableStateMapOf<Any, Rect>()
    private val charts = mutableStateMapOf<Any, Rect>()
    val all: List<Rect> get() = texts.values.toList()

    /** Where dots mean something: a flake among them would look like a value. */
    val dotted: List<Rect> get() = charts.values.toList()

    fun stands(key: Any, what: LayoutCoordinates, chart: Boolean) {
        val place = sky?.takeIf { it.isAttached }?.localBoundingBoxOf(what, clipBounds = false) ?: return
        val places = if (chart) charts else texts
        if (places[key] != place) places[key] = place
    }
    fun gone(key: Any) { texts.remove(key); charts.remove(key) }

    companion object {
        /** On the sky's node, for the test that measures the contrast with the places the sky itself knows. */
        val Key = SemanticsPropertyKey<SkyTexts>("SkyTexts")
    }
}

internal val LocalSkyTexts = staticCompositionLocalOf<SkyTexts?> { null }

/** For every text on a [WeatherSky], and for a [chart] with dots on it. Without a sky around it does nothing. */
@Composable
internal fun Modifier.onSky(chart: Boolean = false): Modifier {
    val texts = LocalSkyTexts.current ?: return this
    val key = remember { Any() }
    DisposableEffect(texts) { onDispose { texts.gone(key) } }
    return onGloballyPositioned { texts.stands(key, it, chart) }
}

/** How strong something in the sky may be: [behind] a text, 1 from [soft] pixels away on, and gently between. */
internal class Quiet(val texts: List<Rect>, private val behind: Float, private val soft: Float) {
    fun at(left: Float, top: Float, right: Float, bottom: Float): Float {
        val near = texts.minOfOrNull { hypot(maxOf(0f, it.left - right, left - it.right), maxOf(0f, it.top - bottom, top - it.bottom)) } ?: return 1f
        val x = (near / soft).coerceAtMost(1f)
        return behind + (1f - behind) * x * x * (3f - 2f * x)
    }

    /** Which part of [width] has the most room beside all texts, and how much to each side; [pick] in 0..1 chooses among equally good ones. */
    fun gap(width: Float, pick: Float): Pair<Float, Float> {
        val rooms = List(39) { i -> width * (.12f + .76f * i / 38) }.map { x -> x to (texts.minOfOrNull { maxOf(0f, it.left - x, x - it.right) } ?: width) }
        val most = rooms.maxOf { it.second }
        return rooms.filter { it.second >= most * .75f }.let { it[(pick * it.size).toInt().coerceAtMost(it.lastIndex)] }
    }
}
