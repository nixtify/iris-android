package app.iris.ui.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.iris.draft.DraftSource
import app.iris.draft.DraftText
import app.iris.draft.TextLine
import app.iris.draft.TextSide
import com.anisync.android.R

/** The text of one row before and after. It is read when the row is opened, off the main thread. */
@Composable
internal fun TextCompare(source: DraftSource, draft: String, obj: String, id: String) {
    val read by produceState<Result<DraftText?>?>(null, source, draft, id) { value = Result.success(source.text(draft, obj, id)) }
    Surface(Modifier.fillMaxWidth().padding(8.dp).testTag("draft-text"), shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val text = read
            when {
                text == null -> CircularProgressIndicator(strokeWidth = 2.dp)
                else -> when (val compared = text.getOrNull()) {
                    null -> Text(stringResource(R.string.draft_unreadable), style = MaterialTheme.typography.bodyMedium)
                    is DraftText.Places -> compared.places.forEachIndexed { i, place ->
                        if (i > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        place.forEach { Compared(it) }
                    }
                    is DraftText.Whole -> {
                        Whole(stringResource(R.string.draft_text_old), compared.old, TextSide.OLD)
                        Whole(stringResource(R.string.draft_text_new), compared.new, TextSide.NEW)
                    }
                }
            }
        }
    }
}

@Composable
private fun Compared(line: TextLine) {
    val words = line.pieces.joinToString("") { it.text }
    val before = stringResource(R.string.draft_text_old)
    val after = stringResource(R.string.draft_text_new)
    // what differs inside a line is bold as well as coloured
    val shown = buildAnnotatedString {
        line.pieces.forEach { piece -> if (piece.marked) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(piece.text) } else append(piece.text) }
    }
    val spoken = when (line.side) { TextSide.OLD -> "$before: $words"; TextSide.NEW -> "$after: $words"; TextSide.BOTH -> words }
    val colors = MaterialTheme.colorScheme
    val (ground, text) = when (line.side) {
        TextSide.OLD -> DiffLook.REMOVED.colors()
        TextSide.NEW -> DiffLook.ADDED.colors()
        TextSide.BOTH -> colors.surface to colors.onSurface
    }
    val sign = when (line.side) { TextSide.OLD -> DiffLook.REMOVED.sign; TextSide.NEW -> DiffLook.ADDED.sign; TextSide.BOTH -> " " }
    Surface(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = spoken }, color = ground, contentColor = text) {
        androidx.compose.foundation.layout.Row(Modifier.padding(horizontal = 4.dp)) {
            Text("$sign ", style = MaterialTheme.typography.bodyMedium)
            Text(shown, style = MaterialTheme.typography.bodyMedium, textDecoration = if (line.side == TextSide.OLD) TextDecoration.LineThrough else null)
        }
    }
}

@Composable
private fun Whole(label: String, text: String, side: TextSide) {
    val look = if (side == TextSide.OLD) DiffLook.REMOVED else DiffLook.ADDED
    val (ground, content) = look.colors()
    Text(label, style = MaterialTheme.typography.labelLarge)
    Surface(Modifier.fillMaxWidth(), color = ground, contentColor = content) { Text(text, Modifier.padding(4.dp), style = MaterialTheme.typography.bodyMedium) }
}
