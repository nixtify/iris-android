package app.iris.ui.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.iris.markdown.Body
import app.iris.markdown.Marker
import app.iris.markdown.Row as MarkdownBlock
import app.iris.markdown.Shown

/** The room at both sides of the page. What is tapped there reaches into it. */
internal val PageEdge = 16.dp
private val Step = 24.dp
private val QuoteStep = 16.dp

/** What can be tapped in a text that is read. */
internal class RowTaps(val onTick: (Marker.Check) -> Unit, val onLink: (words: String, target: String) -> Unit, val onPlace: ((Int) -> Unit)?)

/** One block of a Markdown text. [above] is the block before it, which decides how much room is between them. */
@Composable
internal fun MarkdownRow(row: MarkdownBlock, above: MarkdownBlock?, looks: MarkdownLooks, taps: RowTaps, modifier: Modifier = Modifier) {
    val bar = MaterialTheme.colorScheme.primary
    val check = row.marker as? Marker.Check
    Row(
        modifier.fillMaxWidth().padding(top = gap(row, above), end = PageEdge).drawBehind {
            // the gap above belongs to the quote when it goes on
            repeat(row.quotes) { i ->
                val from = if (above != null && above.quotes > i) -gap(row, above).toPx() else 0f
                drawRoundRect(bar, Offset((PageEdge + QuoteStep * i).toPx(), from), Size(3.dp.toPx(), size.height - from), CornerRadius(1.5.dp.toPx()))
            }
        }.padding(start = (if (check != null) 0.dp else PageEdge) + QuoteStep * row.quotes + Step * (if (row.marker != null) row.indent - 1 else row.indent))
            .then(if (check != null) Modifier.heightIn(min = 48.dp) else Modifier),
        verticalAlignment = if (check != null) Alignment.CenterVertically else Alignment.Top,
    ) {
        when (val marker = row.marker) {
            null -> Unit
            Marker.Bullet -> Text("•", Modifier.widthIn(min = Step), style = looks.text)
            is Marker.Number -> Text(marker.text, Modifier.widthIn(min = Step).padding(end = 4.dp), style = looks.text)
            is Marker.Check -> Tick(marker.done, words(row.body), Modifier.size(width = PageEdge + 36.dp, height = 48.dp)) { taps.onTick(marker) }
        }
        val whole = when { check?.done == true -> looks.done; row.quotes > 0 -> looks.quote; else -> null }
        when (val body = row.body) {
            Body.Line -> HorizontalDivider(Modifier.padding(vertical = 8.dp).weight(1f))
            is Body.Words -> Words(body.shown, if (body.heading > 0) looks.heading(body.heading) else looks.text, whole, looks, taps, Modifier.weight(1f).then(if (body.heading > 0) Modifier.semantics { heading() } else Modifier))
            is Body.Typed -> Words(body.shown, looks.code, whole, looks, taps, Modifier.weight(1f))
            is Body.Code -> Box(Modifier.weight(1f).background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(if (row.continues) 0.dp else 14.dp)).padding(12.dp)) {
                Words(body.shown, looks.code, null, looks, taps, Modifier.fillMaxWidth())
            }
        }
    }
}

private fun words(body: Body) = when (body) { is Body.Words -> body.shown.text; is Body.Typed -> body.shown.text; is Body.Code -> body.shown.text; Body.Line -> "" }

private fun gap(row: MarkdownBlock, above: MarkdownBlock?): Dp = when {
    above == null || row.continues -> 0.dp
    (row.body as? Body.Words)?.let { it.heading > 0 } == true -> 20.dp
    row.marker is Marker.Check && above.marker is Marker.Check -> 0.dp
    row.marker != null && above.indent > 0 -> 8.dp
    (above.body as? Body.Words)?.let { it.heading > 0 } == true -> if (row.marker is Marker.Check) 0.dp else 4.dp
    else -> 12.dp
}

/** A box to tick, named by the words behind it. It is drawn behind a room of [PageEdge], which can be tapped too. */
@Composable
internal fun Tick(done: Boolean, name: String, modifier: Modifier = Modifier, onTick: () -> Unit) {
    val tick by rememberUpdatedState(onTick)
    Box(modifier.toggleable(done, role = Role.Checkbox) { tick() }.semantics { contentDescription = name }, contentAlignment = Alignment.CenterStart) {
        Checkbox(done, onCheckedChange = null, Modifier.padding(start = PageEdge))
    }
}

@Composable
private fun Words(shown: Shown, style: TextStyle, whole: SpanStyle?, looks: MarkdownLooks, taps: RowTaps, modifier: Modifier) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val now by rememberUpdatedState(taps)
    val text = remember(shown, whole, looks) { looks.read(shown, whole) { words, target -> now.onLink(words, target) } }
    val place = if (taps.onPlace == null) Modifier else Modifier.pointerInput(shown) {
        detectTapGestures { at -> layout?.let { now.onPlace?.invoke(shown.placeOf(it.getOffsetForPosition(at))) } }
    }
    Text(text, modifier.then(place), style = style, onTextLayout = { layout = it })
}
