package app.iris.ui.persona

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.iris.persona.PartChange
import app.iris.persona.PersonaPart
import com.anisync.android.R
import com.anisync.android.presentation.components.orion.OrionAccent
import com.anisync.android.presentation.components.orion.orionTonal
import com.anisync.android.presentation.settings.SettingsBlock

/** A piece of a character's text under its [title]. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PartItem(title: String, text: String) = SettingsBlock(contentPadding = PaddingValues(16.dp)) {
    Text(title, style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary)
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
}

/** The same for one that was [before] something else, null when it was not. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PartItem(title: String, text: String, before: String?) {
    if (before == null || before == text) return PartItem(title, text)
    SettingsBlock(contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChangeMark(PartChange.Kind.CHANGED)
            Text(title, style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary)
        }
        Versions(before, text, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.onSurface)
    }
}

/**
 * A piece of a character that is not taken yet: what the model would read and, smaller, what only the menu shows; both are a stranger's
 * words. With [marked] it takes the place of an older one: a sign and a word say what becomes of the piece, and what is gone stands
 * struck out above what comes instead.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PartItem(change: PartChange, marked: Boolean) = SettingsBlock(contentPadding = PaddingValues(16.dp)) {
    val old = change.old.takeIf { change.kind != PartChange.Kind.SAME }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (marked && change.kind != PartChange.Kind.SAME) ChangeMark(change.kind)
        androidx.compose.foundation.layout.Column { Versions(old, change.now, MaterialTheme.typography.titleSmallEmphasized, MaterialTheme.colorScheme.primary) { partTitle(it) } }
    }
    Versions(old, change.now, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.onSurface) { it.text.ifEmpty { stringResource(R.string.persona_import_no_addition) } }
    Versions(old, change.now, MaterialTheme.typography.bodySmall, MaterialTheme.colorScheme.onSurfaceVariant) { menuText(it) }
}

/** [text] of the piece as it is now, below the one it had if that was another. */
@Composable
private fun Versions(old: PersonaPart?, now: PersonaPart?, style: TextStyle, color: Color, text: @Composable (PersonaPart) -> String?) =
    Versions(old?.let { text(it) }, now?.let { text(it) }, style, color)

@Composable
private fun Versions(before: String?, after: String?, style: TextStyle, color: Color) {
    if (before != null && before != after) {
        val gone = stringResource(R.string.persona_change_before, before)
        Text(before, Modifier.clearAndSetSemantics { contentDescription = gone }, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, textDecoration = TextDecoration.LineThrough)
    }
    if (after != null) Text(after, style = style, color = color)
}

@Composable
private fun partTitle(part: PersonaPart): String {
    val step = part.step ?: return part.name
    val title = stringResource(R.string.persona_text_step, part.name, step)
    return if (part.isDefault) stringResource(R.string.persona_import_default, title) else title
}

@Composable
private fun menuText(part: PersonaPart): String? {
    val about = part.about ?: return null
    val menu = part.example?.let { stringResource(R.string.persona_import_menu_example, about, it) } ?: stringResource(R.string.persona_import_menu, about)
    return if (part.mayDecline) menu + "\n" + stringResource(R.string.persona_import_may_decline) else menu
}

/** The sign of a change with its colour (docs/DESIGN.md, 7); TalkBack says the word. */
@Composable
private fun ChangeMark(kind: PartChange.Kind) {
    val (sign, word, colors) = when (kind) {
        PartChange.Kind.NEW -> Triple("+", R.string.persona_change_new, orionTonal(OrionAccent.Green))
        PartChange.Kind.REMOVED -> Triple("\u2212", R.string.persona_change_removed, MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer)
        else -> Triple("~", R.string.persona_change_changed, MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer)
    }
    val said = stringResource(word)
    // grows with the text
    Box(Modifier.size(22.dp * LocalDensity.current.fontScale).background(colors.first, CircleShape).clearAndSetSemantics { contentDescription = said }, contentAlignment = Alignment.Center) {
        Text(sign, style = MaterialTheme.typography.labelLarge, color = colors.second)
    }
}
