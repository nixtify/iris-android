package app.iris.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisync.android.R

/**
 * The way from the top level to the open folder, each part a button. When it does not fit, the folder right above stays and "…" stands
 * for the others: a tap on it lists them.
 */
@Composable
internal fun PathBar(above: List<Place>, onOpen: (String?) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 12.dp).testTag("path")) {
        val room = maxWidth
        val style = MaterialTheme.typography.titleSmall
        val measurer = rememberTextMeasurer()
        val wanted = with(LocalDensity.current) { above.fold(0.dp) { sum, place -> sum + maxOf(ButtonSize, measurer.measure(place.name, style, maxLines = 1).size.width.toDp() + ButtonPadding * 2 + 1.dp) + ArrowSize } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (wanted <= room || above.size < 2) above.forEach { Part(it.name) { onOpen(it.id) } }
            else { Left(above.dropLast(1), onOpen); Part(above.last().name) { onOpen(above.last().id) } }
        }
    }
}

private val ButtonSize = 48.dp
private val ButtonPadding = 8.dp
private val ArrowSize = 20.dp

@Composable
private fun Part(name: String, onTap: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    PathButton(name, Modifier.weight(1f, fill = false), onTap)
    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(ArrowSize), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** "…" and the menu of the folders it stands for, the nearest one last, as on the way there. */
@Composable
private fun Left(out: List<Place>, onOpen: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val label = stringResource(R.string.notes_path_more)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box {
            PathButton("…", Modifier.semantics { contentDescription = label }) { open = true }
            DropdownMenu(open, { open = false }) { out.forEach { DropdownMenuItem({ Text(it.name) }, { open = false; onOpen(it.id) }) } }
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(ArrowSize), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PathButton(name: String, modifier: Modifier, onTap: () -> Unit) =
    Box(modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onTap).heightIn(min = ButtonSize).widthIn(min = ButtonSize).padding(horizontal = ButtonPadding), Alignment.CenterStart) {
        Text(name, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
