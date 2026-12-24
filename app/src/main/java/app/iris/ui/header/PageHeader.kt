@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.iris.ui.header

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.graphics.shapes.RoundedPolygon
import app.iris.ui.list.BarAction
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionSpinner
import com.anisync.android.presentation.components.orion.orionTonal
import kotlin.math.ceil
import kotlin.math.roundToInt

/** What a page says about itself in its header: name, a line below it, and a shape with an icon in the page's own hue. */
data class PageTitle(val name: String, val summary: String, val icon: ImageVector, val accent: Color, val shape: RoundedPolygon)

/** The heights of a [PageHeader], both below the status bar. */
object PageHeaderHeight {
    val Bar = 64.dp
    val Open = 128.dp
}

private val Edge = 16.dp
private val Inset = 4.dp
private val ButtonRow = 48.dp
/** Free below the open header's text. */
private val Bottom = 8.dp
/** Between the row of the back button and [Bottom], for the name and the line below it. */
private val TextRoom = PageHeaderHeight.Open - Inset - ButtonRow - Bottom
/** Where the name starts in the bar: right of the back button. */
private val BarText = Inset + ButtonRow + 4.dp
/** Of its font size, with room for the descenders. */
private const val TITLE_LINE = 1.3f

/**
 * The header of a page inside a [CollapsibleHeaderLayout], between the two heights of [PageHeaderHeight]. The back button stays
 * where it is; the name travels from below it to its right, the rest goes. Text that is too large for the room gets smaller.
 * [actions] stand at the other end of the back button's row and stay there too.
 */
@Composable
fun PageHeader(title: PageTitle, collapseFraction: Float, statusBar: Dp, onBack: () -> Unit, modifier: Modifier = Modifier, actions: List<BarAction> = emptyList()) {
    val page = MaterialTheme.colorScheme.background
    val motion = MaterialTheme.motionScheme
    val tint by animateColorAsState(orionTonal(title.accent).first, motion.defaultEffectsSpec(), label = "page-tint")
    Box(modifier.fillMaxSize().drawBehind { drawRect(Brush.verticalGradient(listOf(tint, page))) }.clipToBounds()) {
        AnimatedContent(
            targetState = title, contentKey = { it.name }, label = "page-title",
            // The old name goes faster than the new one comes: they stand in the same place.
            // Without a size transform: the height is the header's, and a second animation of it would pull the name out of place.
            transitionSpec = { (fadeIn(motion.slowEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())) using null },
        ) { TitleAndShape(it, collapseFraction, statusBar, ButtonRow * actions.size) }
        IconButton(onClick = onBack, Modifier.padding(start = Inset, top = statusBar + Inset).testTag("page-back")) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.local_back), tint = MaterialTheme.colorScheme.onSurface)
        }
        Row(Modifier.align(Alignment.TopEnd).padding(end = Inset, top = statusBar + Inset)) {
            actions.forEach { action -> IconButton(action.run, enabled = action.enabled) { Icon(action.icon, stringResource(action.label), tint = MaterialTheme.colorScheme.onSurface) } }
        }
    }
}

@Composable
private fun TitleAndShape(title: PageTitle, collapsed: Float, statusBar: Dp, actions: Dp) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val hue = orionTonal(title.accent).second
    val style = type.headlineMediumEmphasized
    // Auto size only looks at the width of a text that ends in "…", so the height is limited here. Large type grows less than small
    // type on Android 14 and newer, and a line keeps its proportion to its font, so the line height is not converted by itself.
    val largest = with(LocalDensity.current) {
        val summary = type.bodyMedium.fontSize.toPx() * type.bodyMedium.lineHeight.value / type.bodyMedium.fontSize.value
        minOf(style.fontSize.toPx(), (TextRoom.toPx() - ceil(summary)) / TITLE_LINE).toSp()
    }
    Layout(
        contents = listOf(
            {
                Text(
                    title.name, Modifier.semantics { heading() }.testTag("page-title"), color = colors.onSurface, style = style.copy(lineHeight = TITLE_LINE.em),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = largest),
                )
            },
            { Text(title.summary, Modifier.testTag("page-summary"), style = type.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            {
                Box(Modifier.size(ButtonRow), contentAlignment = Alignment.Center) {
                    OrionSpinner(title.shape, hue.copy(.16f), ButtonRow, periodMs = 18_000)
                    Icon(title.icon, null, Modifier.size(24.dp), tint = hue)
                }
            },
        ),
        modifier = Modifier.fillMaxSize(),
    ) { (names, summaries, shapes), constraints ->
        val width = constraints.maxWidth
        val edge = Edge.roundToPx()
        val firstRow = (statusBar + Inset + ButtonRow / 2).toPx()
        val belowRow = (statusBar + Inset + ButtonRow).roundToPx()
        val room = TextRoom.roundToPx()

        val shape = shapes.first().measure(Constraints())
        val wide = (width - 3 * edge - shape.width).coerceAtLeast(0)
        val summary = summaries.first().measure(Constraints(maxWidth = wide, maxHeight = room / 2))
        val name = names.first().measure(Constraints(maxWidth = wide, maxHeight = room - summary.height))

        // The name is laid out once, for the open header, and only ever shrinks on its way to the bar: to the size of a title there,
        // and further when it is too long to stand between the back button and the actions.
        val barRoom = width - (BarText + actions + (if (actions == 0.dp) Edge else Inset)).toPx()
        val barScale = minOf(1f, type.titleLarge.fontSize.toPx() * TITLE_LINE / name.height, barRoom / name.width.coerceAtLeast(1))
        val scale = lerp(1f, barScale, collapsed)
        val openTop = belowRow + (room - name.height - summary.height) / 2f
        val middle = lerp(openTop + name.height / 2f, firstRow, collapsed)
        // To the side first, so that it passes the back button instead of crossing it.
        val left = lerp(edge.toFloat(), BarText.toPx(), ramp(collapsed, 0f, .6f))
        layout(width, constraints.maxHeight) {
            name.placeRelativeWithLayer(left.roundToInt(), (middle - name.height / 2f).roundToInt()) {
                scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, .5f)
            }
            val summaryAlpha = 1f - ramp(collapsed, 0f, .4f)
            if (summaryAlpha > 0f) summary.placeRelativeWithLayer(left.roundToInt(), (middle + name.height * scale / 2f).roundToInt()) { alpha = summaryAlpha }
            val shapeAlpha = 1f - ramp(collapsed, .1f, .7f)
            if (shapeAlpha > 0f) shape.placeRelativeWithLayer(width - edge - shape.width, constraints.maxHeight - (Bottom + ButtonRow + 2.dp).roundToPx()) {
                alpha = shapeAlpha; scaleX = lerp(.6f, 1f, shapeAlpha); scaleY = scaleX
            }
        }
    }
}
