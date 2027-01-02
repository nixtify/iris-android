package app.iris.ui.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.automirrored.outlined.Segment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iris.draft.ChangeKind
import app.iris.draft.DraftRow
import app.iris.draft.DraftSource
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionAccent
import com.anisync.android.presentation.components.orion.orionTonal

/** How a kind of change looks: a sign, colours and a word together, never a colour alone (docs/DESIGN.md, section 7). */
internal enum class DiffLook(val sign: String, val word: Int) {
    ADDED("+", R.string.draft_kind_added),
    REMOVED("\u2212", R.string.draft_kind_removed),
    CHANGED("~", R.string.draft_kind_changed),
    MOVED("\u2195", R.string.draft_kind_moved),
    MERGED("\u2192", R.string.draft_kind_merged),
    DONE("\u2713", R.string.draft_kind_done);

    /** The ground of the sign's circle and of a chip, and what is written on it. */
    @Composable
    fun colors(): Pair<Color, Color> {
        val scheme = MaterialTheme.colorScheme
        return when (this) {
            // the plain tone reads at 4.0 : 1 in light, under the 4.5 that section 7 asks for
            ADDED -> orionTonal(OrionAccent.Green).let { (ground, text) -> ground to lerp(text, scheme.onSurface, 0.3f) }
            REMOVED -> scheme.errorContainer to scheme.onErrorContainer
            CHANGED -> scheme.tertiaryContainer to scheme.onTertiaryContainer
            MOVED, MERGED -> scheme.secondaryContainer to scheme.onSecondaryContainer
            DONE -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
        }
    }

    companion object {
        fun of(kind: ChangeKind): DiffLook = when (kind) {
            ChangeKind.ADDED -> ADDED
            ChangeKind.REMOVED -> REMOVED
            ChangeKind.CHANGED -> CHANGED
            ChangeKind.MOVED -> MOVED
            ChangeKind.MERGED -> MERGED
        }
    }
}

/** How strong the colour of a kind lies under its whole row. */
internal const val ROW_GROUND = 0.55f

/** One changed thing. A note or an item whose text differs opens the comparison of the two on a tap. */
@Composable
internal fun DiffRow(source: DraftSource, draft: String, row: DraftRow, compact: Boolean, modifier: Modifier = Modifier) {
    var open by rememberSaveable(draft, row.id) { mutableStateOf(false) }
    val kind = row.kinds.firstOrNull() ?: ChangeKind.CHANGED
    val look = DiffLook.of(kind)
    val about = about(row)
    val kinds = row.kinds.map { stringResource(DiffLook.of(it).word) }.joinToString(", ")
    val spoken = listOf("$kinds: ${row.title}", about).filter { it.isNotEmpty() }.joinToString(", ")
    val (ground, text) = look.colors()
    val step = if (compact) 12.dp else 20.dp
    val indent = step * row.path.size.coerceAtMost(MAX_LEVELS)
    val toggle = stringResource(if (open) R.string.draft_hide_text else R.string.draft_show_text)
    Column(Modifier.padding(start = indent).then(modifier).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(ground.copy(alpha = ROW_GROUND))) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = if (row.opens) 48.dp else 40.dp).then(if (row.opens) Modifier.clickable(onClickLabel = toggle) { open = !open } else Modifier)
                .semantics(mergeDescendants = true) { contentDescription = spoken }.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val sign = with(LocalDensity.current) { 22.sp.toDp() }
            Box(Modifier.size(sign).background(ground, CircleShape).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
                Text(look.sign, style = MaterialTheme.typography.labelLarge, color = text)
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f).clearAndSetSemantics {}) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    icon(row.obj)?.let { Icon(it, null, Modifier.padding(end = 4.dp).size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Text(row.title, style = MaterialTheme.typography.bodyLarge, textDecoration = if (kind == ChangeKind.REMOVED) TextDecoration.LineThrough else null)
                }
                if (about.isNotEmpty()) Text(about, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (row.opens) Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, Modifier.size(20.dp))
        }
        if (open) TextCompare(source, draft, row.obj, row.id)
    }
}

/** What there is to say besides the kind and the title: where it comes from or goes, what it was called, what differs in it. */
@Composable
private fun about(row: DraftRow): String {
    val top = stringResource(R.string.draft_top)
    val moved = ChangeKind.MOVED in row.kinds
    return listOfNotNull(
        row.from?.takeIf { moved }?.let { stringResource(R.string.draft_from, it.joinToString(" / ").ifEmpty { top }) },
        row.into?.let { stringResource(R.string.draft_into, it) },
        row.wasTitle?.let { stringResource(R.string.draft_was, it) },
        row.textLines?.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.draft_lines, it, it) },
        row.tagsGiven.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.draft_tags_given, it.joinToString(", ")) },
        row.tagsTaken.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.draft_tags_taken, it.joinToString(", ")) },
        *rememberFieldWords().of(row.fields).toTypedArray(),
        stringResource(R.string.draft_loses).takeIf { row.loses },
    ).joinToString(" · ")
}

private fun icon(obj: String) = when (obj) {
    "folder" -> Icons.Outlined.Folder
    "list" -> Icons.Outlined.Checklist
    "section" -> Icons.AutoMirrored.Outlined.Segment
    "tag" -> Icons.AutoMirrored.Outlined.Label
    else -> null
}

/** The folder or list that the rows below are in, when it is not among them itself: without it nobody sees where something goes. */
@Composable
internal fun PathHeader(row: DraftRow, compact: Boolean) {
    val step = if (compact) 12.dp else 20.dp
    val inList = row.obj == DraftRow.ITEM || row.obj == "section"
    Row(
        Modifier.padding(start = step * (row.path.size - 1).coerceIn(0, MAX_LEVELS) + 8.dp, top = 4.dp).semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (inList) Icons.Outlined.Checklist else Icons.Outlined.Folder, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(4.dp))
        Text(row.path.joinToString(" / "), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Something the same request has done already: a no does not take it back. */
@Composable
internal fun DoneRow(title: String) {
    val (ground, text) = DiffLook.DONE.colors()
    val word = stringResource(DiffLook.DONE.word)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(ground.copy(alpha = ROW_GROUND))
            .semantics(mergeDescendants = true) { contentDescription = "$word: $title" }.padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(DiffLook.DONE.sign, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelLarge, color = text)
        Spacer(Modifier.width(8.dp))
        Text(title, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.bodyMedium)
    }
}

private const val MAX_LEVELS = 3
